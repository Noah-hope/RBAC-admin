package com.rbac2.unified.infrastructure.reactive;

import com.rbac2.unified.infrastructure.persistence.entity.UserAccount;
import com.rbac2.unified.infrastructure.security.DataProtection;
import com.rbac2.unified.infrastructure.security.TokenHash;
import com.rbac2.unified.service.ddd.domain.app.BusinessApplication;
import com.rbac2.unified.service.ddd.domain.permission.ManagementApi;
import com.rbac2.unified.service.ddd.domain.permission.Permission;
import com.rbac2.unified.service.ddd.domain.permission.PermissionCatalog;
import com.rbac2.unified.service.ddd.domain.permission.PermissionType;
import com.rbac2.unified.service.ddd.domain.role.Role;
import com.rbac2.unified.service.ddd.domain.role.RoleHierarchy;
import com.rbac2.unified.service.ddd.domain.role.RoleType;
import com.rbac2.unified.service.ddd.domain.shared.DomainException;
import com.rbac2.unified.service.ddd.domain.shared.ResourceStatus;
import com.rbac2.unified.service.ddd.domain.user.User;
import com.rbac2.unified.service.ddd.domain.user.UserStatus;
import com.rbac2.unified.service.shared.AuthenticationFailure;
import io.r2dbc.spi.Row;
import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Supplier;
import java.util.stream.Collectors;
import org.springframework.r2dbc.core.DatabaseClient;
import org.springframework.transaction.reactive.TransactionalOperator;
import reactor.core.publisher.Mono;

/** 在同一个 R2DBC 读事务中重建并校验身份和授权领域对象。 */
final class ReactiveAuthorizationData {
  private final DatabaseClient database;
  private final TransactionalOperator transaction;
  private final DataProtection protection;

  ReactiveAuthorizationData(DatabaseClient database, TransactionalOperator transaction, DataProtection protection) {
    this.database = database;
    this.transaction = transaction;
    this.protection = protection;
  }

  /** 读模型以有效会话、已验证的授权图和当前事务版本为输入。 */
  record Snapshot(User user, BusinessApplication app, RoleHierarchy hierarchy, PermissionCatalog catalog,
                  Set<Long> grants, long revision) {}

  Mono<Snapshot> read(String token, String subject, Supplier<String> selectApplication) {
    return user(token, subject)
        .flatMap(user -> application(selectApplication.get()).flatMap(app ->
            hierarchy().flatMap(hierarchy -> catalog(app).flatMap(catalog ->
                database.sql("select count(*) as revision from sys_operation_log")
                    .map((row, metadata) -> row.get("revision", Long.class)).one().map(revision -> {
                      Set<Long> grants = catalog.activeIds(user.effectivePermissionIds(hierarchy));
                      return new Snapshot(user, app, hierarchy, catalog, grants, revision);
                    })))));
  }

  /** 保持主查询和后续接口、角色码查询的读视图一致。 */
  <T> Mono<T> consistent(Mono<T> read) {
    return transaction.transactional(read);
  }

  /** 应用角色码仍使用既有应用映射，未启用映射时返回提供该应用权限的角色 ID。 */
  Mono<List<String>> roleCodes(Snapshot snapshot) {
    User user = snapshot.user();
    BusinessApplication app = snapshot.app();
    RoleHierarchy hierarchy = snapshot.hierarchy();
    if (!app.isRoleCodesEnabled()) {
      return Mono.just(user.rolesGrantingPermissionsIn(app.getId(), hierarchy, snapshot.catalog())
          .stream().map(String::valueOf).toList());
    }
    Set<Long> roles = user.effectiveBusinessRoleIds(hierarchy);
    if (roles.isEmpty()) {
      return Mono.just(List.of());
    }
    return database.sql("""
        select distinct role_code from sys_application_role_code
        where application_id=:application and role_id in (:roles)
        order by role_code
        """).bind("application", app.getId()).bind("roles", roles)
        .map((row, metadata) -> row.get("role_code", String.class)).all().collectList();
  }

  /** 查找应用的接口及其权限关联。 */
  Mono<ManagementApi> api(Snapshot snapshot, String operation) {
    return database.sql("select id from sys_api where application_id=:application and operation_id=:operation")
        .bind("application", snapshot.app().getId()).bind("operation", operation)
        .map((row, metadata) -> row.get("id", Long.class)).one()
        .switchIfEmpty(Mono.error(new DomainException(DomainException.Reason.NOT_FOUND, "API未登记。")))
        .flatMap(id -> database.sql("select permission_id from sys_api_permission where api_id=:id")
            .bind("id", id).map((row, metadata) -> row.get("permission_id", Long.class))
            .all().collect(Collectors.toSet()).map(ids ->
                new ManagementApi(id, snapshot.app().getCode(), operation, ids)));
  }

  private Mono<User> user(String token, String subject) {
    return database.sql("""
        select u.* from sys_session s join sys_user u on u.id=s.user_id
        where s.token_hash=:token and s.expires_at>:now and u.deleted_at is null
        """).bind("token", TokenHash.sha256(token)).bind("now", LocalDateTime.now(ZoneOffset.UTC))
        .map((row, metadata) -> account(row)).one()
        .filter(account -> account.getId().toString().equals(subject)
            && UserStatus.ACTIVE.name().equals(account.getStatus()))
        .switchIfEmpty(Mono.error(new AuthenticationFailure(AuthenticationFailure.Reason.UNAUTHENTICATED)))
        .flatMap(account -> database.sql("select role_id from sys_user_role where user_id=:id")
            .bind("id", account.getId()).map((row, metadata) -> row.get("role_id", Long.class))
            .all().collect(Collectors.toSet()).map(ids -> {
              protection.verify(account.getRoleSetMac(), protection.relationMac("user-roles", account.getId(), ids));
              return new User(account.getId(), account.getUsername(), protection.name(account), account.getDepartmentId(),
                  account.getPasswordHash(), UserStatus.valueOf(account.getStatus()), ids);
            }));
  }

  private UserAccount account(Row row) {
    UserAccount account = new UserAccount();
    account.setId(row.get("id", Long.class));
    account.setUsername(row.get("username", String.class));
    account.setName(row.get("name", String.class));
    account.setDepartmentId(row.get("department_id", Long.class));
    account.setPasswordHash(row.get("password_hash", String.class));
    account.setStatus(row.get("status", String.class));
    account.setNameCiphertext(row.get("name_ciphertext", byte[].class));
    account.setPhoneCiphertext(row.get("phone_ciphertext", byte[].class));
    account.setProfileMac(row.get("profile_mac", byte[].class));
    account.setRoleSetMac(row.get("role_set_mac", byte[].class));
    return account;
  }

  private Mono<BusinessApplication> application(String code) {
    return database.sql("select id, code, name, role_codes_enabled, status from sys_application where code=:code")
        .bind("code", code).map((row, metadata) -> new BusinessApplication(
            row.get("id", Long.class), row.get("code", String.class), row.get("name", String.class),
            Boolean.TRUE.equals(row.get("role_codes_enabled", Boolean.class)),
            ResourceStatus.valueOf(row.get("status", String.class))))
        .one().switchIfEmpty(Mono.error(new DomainException(DomainException.Reason.NOT_FOUND, "应用不存在。")));
  }

  private Mono<PermissionCatalog> catalog(BusinessApplication app) {
    return database.sql("select id, parent_id, name, code, type, status from sys_permission where application_id=:id")
        .bind("id", app.getId()).map((row, metadata) -> new Permission(
            row.get("id", Long.class), app.getId(), row.get("parent_id", Long.class), row.get("name", String.class),
            row.get("code", String.class), PermissionType.valueOf(row.get("type", String.class)),
            app.isActive() && ResourceStatus.ACTIVE.name().equals(row.get("status", String.class))))
        .all().collectList().map(PermissionCatalog::new);
  }

  private Mono<RoleHierarchy> hierarchy() {
    return links("select role_id, permission_id as member_id from sys_role_permission")
        .flatMap(direct -> links("select role_id, inherited_role_id as member_id from sys_role_inheritance")
            .flatMap(parents -> database.sql("select id, name, description, role_type, status, permission_set_mac from sys_role")
                .map((row, metadata) -> role(row, direct, parents)).all().collectList().map(RoleHierarchy::of)));
  }

  /** 先读取关联再逐个重建角色并校验直接授权签名。 */
  private Role role(Row row, Map<Long, Set<Long>> direct, Map<Long, Set<Long>> parents) {
    long id = row.get("id", Long.class);
    Set<Long> permissions = direct.getOrDefault(id, Set.of());
    protection.verify(row.get("permission_set_mac", byte[].class),
        protection.relationMac("role-permissions", id, permissions));
    return new Role(id, row.get("name", String.class), row.get("description", String.class),
        RoleType.valueOf(row.get("role_type", String.class)), permissions, parents.getOrDefault(id, Set.of()),
        ResourceStatus.valueOf(row.get("status", String.class)));
  }

  private Mono<Map<Long, Set<Long>>> links(String query) {
    return database.sql(query).map((row, metadata) ->
        Map.entry(row.get("role_id", Long.class), row.get("member_id", Long.class))).all()
        .collect(Collectors.groupingBy(Map.Entry::getKey, Collectors.mapping(Map.Entry::getValue, Collectors.toSet())));
  }
}
