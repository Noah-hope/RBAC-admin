package com.rbac2.unified.infrastructure.ddd;

import com.rbac2.unified.infrastructure.reactive.ReactiveAuthorizationRows;
import com.rbac2.unified.service.ddd.domain.model.ApplicationAdmission.Snapshot;
import com.rbac2.unified.service.ddd.domain.model.BusinessApplication;
import com.rbac2.unified.service.ddd.domain.model.ManagementApi;
import com.rbac2.unified.service.ddd.domain.model.Permission;
import com.rbac2.unified.service.ddd.domain.model.PermissionCatalog;
import com.rbac2.unified.service.ddd.domain.model.PermissionType;
import com.rbac2.unified.service.ddd.domain.model.ResourceStatus;
import com.rbac2.unified.service.ddd.domain.model.Role;
import com.rbac2.unified.service.ddd.domain.model.RoleHierarchy;
import com.rbac2.unified.service.ddd.domain.model.RoleType;
import com.rbac2.unified.service.ddd.domain.model.User;
import com.rbac2.unified.service.ddd.domain.model.UserStatus;
import com.rbac2.unified.service.ddd.domain.repository.DddReactiveAccessReader;
import com.rbac2.unified.service.shared.ManagementFailure;
import java.util.List;
import java.util.Set;
import java.util.function.Supplier;
import lombok.RequiredArgsConstructor;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Profile;
import org.springframework.stereotype.Repository;
import reactor.core.publisher.Mono;

/** 在 R2DBC 快照上重建 DDD 所需的授权对象。 */
@Repository
@Profile("ddd & !fullpower")
@ConditionalOnProperty(name = "rbac.authorization.reactive.enabled", havingValue = "true")
@RequiredArgsConstructor
public class DddR2dbcAuthorizationReader implements DddReactiveAccessReader {
  private final ReactiveAuthorizationRows rows;

  /** 在会话有效时读取目标应用的授权快照。 */
  @Override
  public Mono<Snapshot> read(String token, String subject, Supplier<String> selectApplication) {
    return rows.account(token, subject)
        .map(row -> new User(row.id(), row.username(), row.name(), row.department(),
            row.passwordHash(), UserStatus.ACTIVE, row.roles()))
        .flatMap(user -> application(selectApplication.get()).flatMap(app -> hierarchy().flatMap(hierarchy ->
            catalog(app).flatMap(catalog -> rows.revision()
                .map(revision -> new Snapshot(user, app, hierarchy, catalog, revision))))));
  }

  /** 在同一读取边界内执行响应式查询。 */
  @Override
  public <T> Mono<T> consistent(Mono<T> read) {
    return rows.consistent(read);
  }

  /** 查找角色在目标应用中的外部编码。 */
  @Override
  public Mono<List<String>> roleCodes(long applicationId, Set<Long> roles) {
    return rows.roleCodes(applicationId, roles);
  }

  /** 读取指定操作对应的接口及其权限。 */
  @Override
  public Mono<ManagementApi> api(BusinessApplication app, String operation) {
    return rows.api(app.getId(), operation)
        .switchIfEmpty(Mono.error(new ManagementFailure(ManagementFailure.Reason.NOT_FOUND, "API未登记。")))
        .map(api -> new ManagementApi(api.id(), app.getCode(), api.operation(), api.permissions()));
  }

  private Mono<BusinessApplication> application(String code) {
    return rows.application(code).map(row -> new BusinessApplication(row.id(), row.code(), row.name(),
        row.mappedRoles(), ResourceStatus.valueOf(row.status())))
        .switchIfEmpty(Mono.error(new ManagementFailure(ManagementFailure.Reason.NOT_FOUND, "应用不存在。")));
  }

  /** 加载目标应用内的权限目录。 */
  private Mono<PermissionCatalog> catalog(BusinessApplication app) {
    return rows.permissions(app.getId()).map(items -> new PermissionCatalog(items.stream()
        .map(row -> new Permission(row.id(), row.application(), row.parent(), row.name(), row.code(),
            PermissionType.valueOf(row.type()), app.isActive() && "ACTIVE".equals(row.status()))).toList()));
  }

  /** 根据角色授权和继承关系还原角色层次。 */
  private Mono<RoleHierarchy> hierarchy() {
    return rows.roles().map(items -> RoleHierarchy.of(items.stream().map(row -> new Role(row.id(), row.name(),
        row.description(), RoleType.valueOf(row.type()), row.permissions(), row.parents(),
        ResourceStatus.valueOf(row.status()))).toList()));
  }
}
