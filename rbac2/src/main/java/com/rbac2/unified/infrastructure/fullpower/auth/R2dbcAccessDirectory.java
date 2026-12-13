package com.rbac2.unified.infrastructure.fullpower.auth;

import static com.rbac2.unified.service.shared.ManagementFailure.Reason.NOT_FOUND;

import com.rbac2.unified.infrastructure.reactive.ReactiveAuthorizationRows;
import com.rbac2.unified.infrastructure.reactive.ReactiveAuthorizationRows.Permission;
import com.rbac2.unified.service.fullpower.domain.gateway.ReactiveAccessReader;
import com.rbac2.unified.service.fullpower.domain.model.AccountAccess.App;
import com.rbac2.unified.service.fullpower.domain.model.AccountAccess.Route;
import com.rbac2.unified.service.fullpower.domain.model.ReactiveAccountAccess.Access;
import com.rbac2.unified.service.fullpower.domain.model.ReactiveAccountAccess.Account;
import com.rbac2.unified.service.fullpower.domain.model.ResourceStatus;
import com.rbac2.unified.service.fullpower.domain.model.Role;
import com.rbac2.unified.service.fullpower.domain.model.RoleHierarchy.Snapshot;
import com.rbac2.unified.service.fullpower.domain.model.RoleType;
import com.rbac2.unified.service.fullpower.domain.model.TokenAudience;
import com.rbac2.unified.service.shared.EffectiveAuthorization;
import com.rbac2.unified.service.shared.EffectiveAuthorization.PermissionState;
import com.rbac2.unified.service.shared.ManagementFailure;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;
import lombok.RequiredArgsConstructor;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Profile;
import org.springframework.stereotype.Repository;
import reactor.core.publisher.Mono;

/** 复用 R2DBC 快照和完整性校验，为 FullPower 装配授权端口状态。 */
@Repository
@Profile("fullpower")
@ConditionalOnProperty(name = "rbac.authorization.reactive.enabled", havingValue = "true")
@RequiredArgsConstructor
public class R2dbcAccessDirectory implements ReactiveAccessReader {
  private final ReactiveAuthorizationRows rows;

  /** 校验账号后加载目标应用和授权图。 */
  @Override
  public Mono<Access> read(String token, String subject, TokenAudience audience, String applicationCode) {
    return rows.account(token, subject).map(row ->
        new Account(row.id(), row.username(), row.name(), row.department(), row.roles()))
        .flatMap(account -> rows.application(audience.application(applicationCode))
            .switchIfEmpty(Mono.error(new ManagementFailure(NOT_FOUND, "应用不存在。")))
            .map(row -> new App(row.id(), row.name(), row.code(), "ACTIVE".equals(row.status()), row.mappedRoles()))
            .flatMap(app -> graph(app).flatMap(graph -> rows.revision()
                .map(revision -> new Access(app, account, graph, revision)))));
  }

  /** 查找指定应用的操作。 */
  @Override
  public Mono<Route> operation(long app, String operation) {
    return rows.api(app, operation).map(row -> new Route(row.id(), row.operation(), row.method(), row.permissions()))
        .switchIfEmpty(Mono.error(new ManagementFailure(NOT_FOUND, "API未登记。")));
  }

  /** 读取业务角色映射。 */
  @Override
  public Mono<List<String>> roleCodes(long app, Set<Long> roles) {
    return rows.roleCodes(app, roles);
  }

  /** 将读取限制在同一事务快照内。 */
  @Override
  public <T> Mono<T> consistent(Mono<T> work) {
    return rows.consistent(work);
  }

  private Mono<Snapshot> graph(App app) {
    return rows.roles().flatMap(roles -> rows.permissions(app.id()).map(permissions -> {
      Map<Long, Role> roleStates = roles.stream().collect(Collectors.toMap(ReactiveAuthorizationRows.Role::id,
          role -> Role.restore(role.id(), RoleType.valueOf(role.type()), role.name(), role.description(),
              ResourceStatus.valueOf(role.status()), role.permissions(), role.parents(), null)));
      Set<Long> enabled = app.enabled() ? Set.of(app.id()) : Set.of();
      Map<Long, PermissionState> indexed = permissions.stream().collect(Collectors.toMap(Permission::id,
          row -> new PermissionState(app.id(), row.parent(), "ACTIVE".equals(row.status()))));
      return new Snapshot(roleStates, permissions.stream().collect(Collectors.toMap(Permission::id,
          permission -> new com.rbac2.unified.service.fullpower.domain.model.Permission(permission.id(),
              permission.name(), permission.code(), permission.type(), permission.parent(), app.id(), app.code(),
              app.name(), EffectiveAuthorization.available(permission.id(), indexed, enabled)))));
    }));
  }
}
