package com.rbac2.unified.infrastructure.reactive;

import com.rbac2.unified.infrastructure.persistence.entity.UserAccount;
import com.rbac2.unified.infrastructure.security.DataProtection;
import com.rbac2.unified.infrastructure.security.TokenHash;
import com.rbac2.unified.service.shared.AuthenticationFailure;
import io.r2dbc.spi.Row;
import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;
import org.springframework.r2dbc.core.DatabaseClient;
import org.springframework.transaction.reactive.TransactionalOperator;
import reactor.core.publisher.Mono;

/** 共享 R2DBC 授权读取，提供经校验的数据库快照。 */
public final class ReactiveAuthorizationRows {
  private final DatabaseClient database;
  private final TransactionalOperator transaction;
  private final DataProtection protection;

  ReactiveAuthorizationRows(DatabaseClient database, TransactionalOperator transaction, DataProtection protection) {
    this.database = database;
    this.transaction = transaction;
    this.protection = protection;
  }

  public record Account(long id, String username, String name, Long department, String passwordHash, Set<Long> roles) {}

  public record App(long id, String code, String name, boolean mappedRoles, String status) {}

  public record Role(long id, String name, String description, String type, String status,
                     Set<Long> permissions, Set<Long> parents) {}

  public record Permission(long id, Long parent, String name, String code, String type, long application, String status) {}

  public record Api(long id, String operation, String method, Set<Long> permissions) {}

  /** 在一致的读事务内核对会话和授权数据。 */
  public <T> Mono<T> consistent(Mono<T> read) {
    return transaction.transactional(read);
  }

  /** 通过服务端会话校验主体和账号，并验证直接角色签名。 */
  public Mono<Account> account(String token, String subject) {
    return database.sql("""
        select u.* from sys_session s join sys_user u on u.id=s.user_id
        where s.token_hash=:token and s.expires_at>:now and u.deleted_at is null
        """).bind("token", TokenHash.sha256(token)).bind("now", LocalDateTime.now(ZoneOffset.UTC))
        .map((row, metadata) -> account(row)).one()
        .filter(account -> account.getId().toString().equals(subject) && "ACTIVE".equals(account.getStatus()))
        .switchIfEmpty(Mono.error(new AuthenticationFailure(AuthenticationFailure.Reason.UNAUTHENTICATED)))
        .flatMap(account -> database.sql("select role_id from sys_user_role where user_id=:id")
            .bind("id", account.getId()).map((row, metadata) -> row.get("role_id", Long.class))
            .all().collect(Collectors.toSet()).map(ids -> {
              protection.verify(account.getRoleSetMac(), protection.relationMac("user-roles", account.getId(), ids));
              return new Account(account.getId(), account.getUsername(), protection.name(account), account.getDepartmentId(),
                  account.getPasswordHash(), ids);
            }));
  }

  public Mono<App> application(String code) {
    return database.sql("select id, code, name, role_codes_enabled, status from sys_application where code=:code")
        .bind("code", code).map((row, metadata) -> new App(row.get("id", Long.class),
            row.get("code", String.class), row.get("name", String.class),
            Boolean.TRUE.equals(row.get("role_codes_enabled", Boolean.class)), row.get("status", String.class))).one();
  }

  public Mono<List<Permission>> permissions(long app) {
    return database.sql("""
        select id, parent_id, name, code, type, application_id, status from sys_permission
        where application_id=:app order by id
        """).bind("app", app).map((row, metadata) -> new Permission(row.get("id", Long.class),
            row.get("parent_id", Long.class), row.get("name", String.class), row.get("code", String.class),
            row.get("type", String.class), row.get("application_id", Long.class), row.get("status", String.class)))
        .all().collectList();
  }

  /** 批量读取角色的直接授权和继承，并验证直接权限签名。 */
  public Mono<List<Role>> roles() {
    return links("select role_id, permission_id as member_id from sys_role_permission")
        .flatMap(direct -> links("select role_id, inherited_role_id as member_id from sys_role_inheritance")
            .flatMap(parents -> database.sql("select id, name, description, role_type, status, permission_set_mac from sys_role")
                .map((row, metadata) -> role(row, direct, parents)).all().collectList()));
  }

  public Mono<Api> api(long app, String operation) {
    return database.sql("select id, http_method from sys_api where application_id=:application and operation_id=:operation")
        .bind("application", app).bind("operation", operation)
        .map((row, metadata) -> new Api(row.get("id", Long.class), operation, row.get("http_method", String.class), Set.of()))
        .one().flatMap(api -> database.sql("select permission_id from sys_api_permission where api_id=:id")
            .bind("id", api.id()).map((row, metadata) -> row.get("permission_id", Long.class))
            .all().collect(Collectors.toSet()).map(ids -> new Api(api.id(), api.operation(), api.method(), ids)));
  }

  public Mono<List<String>> roleCodes(long app, Set<Long> roles) {
    if (roles.isEmpty()) {
      return Mono.just(List.of());
    }
    return database.sql("""
        select distinct role_code from sys_application_role_code
        where application_id=:application and role_id in (:roles)
        order by role_code
        """).bind("application", app).bind("roles", roles)
        .map((row, metadata) -> row.get("role_code", String.class)).all().collectList();
  }

  public Mono<Long> revision() {
    return database.sql("select count(*) as revision from sys_operation_log")
        .map((row, metadata) -> row.get("revision", Long.class)).one();
  }

  private UserAccount account(Row row) {
    UserAccount account = new UserAccount();
    account.setId(row.get("id", Long.class));
    account.setName(row.get("name", String.class));
    account.setUsername(row.get("username", String.class));
    account.setDepartmentId(row.get("department_id", Long.class));
    account.setPasswordHash(row.get("password_hash", String.class));
    account.setStatus(row.get("status", String.class));
    account.setNameCiphertext(row.get("name_ciphertext", byte[].class));
    account.setPhoneCiphertext(row.get("phone_ciphertext", byte[].class));
    account.setProfileMac(row.get("profile_mac", byte[].class));
    account.setRoleSetMac(row.get("role_set_mac", byte[].class));
    return account;
  }

  private Role role(Row row, Map<Long, Set<Long>> direct, Map<Long, Set<Long>> parents) {
    long id = row.get("id", Long.class);
    Set<Long> permissions = direct.getOrDefault(id, Set.of());
    protection.verify(row.get("permission_set_mac", byte[].class),
        protection.relationMac("role-permissions", id, permissions));
    return new Role(id, row.get("name", String.class), row.get("description", String.class),
        row.get("role_type", String.class), row.get("status", String.class), permissions, parents.getOrDefault(id, Set.of()));
  }

  private Mono<Map<Long, Set<Long>>> links(String query) {
    return database.sql(query).map((row, metadata) ->
        Map.entry(row.get("role_id", Long.class), row.get("member_id", Long.class))).all()
        .collect(Collectors.groupingBy(Map.Entry::getKey, Collectors.mapping(Map.Entry::getValue, Collectors.toSet())));
  }
}
