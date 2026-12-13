package com.rbac2.unified.infrastructure.fullpower.auth;

import com.rbac2.unified.infrastructure.reactive.ReactiveAuthorizationRows;
import com.rbac2.unified.infrastructure.reactive.ReactiveAuthorizationRows.Permission;
import com.rbac2.unified.service.fullpower.domain.auth.AccessDirectory.App;
import com.rbac2.unified.service.fullpower.domain.auth.AccessDirectory.Route;
import com.rbac2.unified.service.fullpower.application.auth.ReactiveAccessReader;
import com.rbac2.unified.service.fullpower.domain.role.RoleRepository.Snapshot;
import com.rbac2.unified.service.fullpower.domain.role.RoleRepository.State;
import com.rbac2.unified.service.shared.EffectiveAuthorization;
import com.rbac2.unified.service.shared.EffectiveAuthorization.PermissionState;
import com.rbac2.unified.service.shared.ManagementFailure;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Supplier;
import java.util.stream.Collectors;
import lombok.RequiredArgsConstructor;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Profile;
import org.springframework.stereotype.Repository;
import reactor.core.publisher.Mono;
import static com.rbac2.unified.service.shared.ManagementFailure.Reason.NOT_FOUND;

/** 复用 R2DBC 快照和完整性校验，为 FullPower 装配授权端口状态。 */
@Repository
@Profile("fullpower")
@ConditionalOnProperty(name = "rbac.authorization.reactive.enabled", havingValue = "true")
@RequiredArgsConstructor
public class R2dbcAccessDirectory implements ReactiveAccessReader {
  private final ReactiveAuthorizationRows rows;

  @Override
  public Mono<Access> read(String token, String subject, Supplier<String> applicationCode) {
    return rows.account(token, subject).map(row ->
        new Account(row.id(), row.username(), row.name(), row.department(), row.roles()))
        .flatMap(account -> rows.application(applicationCode.get())
            .switchIfEmpty(Mono.error(new ManagementFailure(NOT_FOUND, "应用不存在。")))
            .map(row -> new App(row.id(), row.name(), row.code(), "ACTIVE".equals(row.status()), row.mappedRoles()))
            .flatMap(app -> graph(app).flatMap(graph -> rows.revision()
                .map(revision -> new Access(app, account, graph, revision)))));
  }

  @Override
  public Mono<Route> operation(long app, String operation) {
    return rows.api(app, operation).map(row -> new Route(row.id(), row.operation(), row.method(), row.permissions()))
        .switchIfEmpty(Mono.error(new ManagementFailure(NOT_FOUND, "API未登记。")));
  }

  @Override
  public Mono<List<String>> roleCodes(long app, Set<Long> roles) {
    return rows.roleCodes(app, roles);
  }

  @Override
  public <T> Mono<T> consistent(Mono<T> work) {
    return rows.consistent(work);
  }

  private Mono<Snapshot> graph(App app) {
    return rows.roles().flatMap(roles -> rows.permissions(app.id()).map(permissions -> {
      Map<Long, State> roleStates = roles.stream().collect(Collectors.toMap(ReactiveAuthorizationRows.Role::id,
          role -> new State(role.id(), role.name(), role.description(), role.type(), role.status(),
              role.permissions(), role.parents())));
      Set<Long> enabled = app.enabled() ? Set.of(app.id()) : Set.of();
      Map<Long, PermissionState> indexed = permissions.stream().collect(Collectors.toMap(Permission::id,
          row -> new PermissionState(app.id(), row.parent(), "ACTIVE".equals(row.status()))));
      return new Snapshot(roleStates, permissions.stream().collect(Collectors.toMap(Permission::id,
          permission -> new com.rbac2.unified.service.fullpower.domain.role.RoleRepository.Permission(permission.id(),
              permission.name(), permission.code(), permission.type(), permission.parent(), app.id(), app.code(),
              app.name(), EffectiveAuthorization.available(permission.id(), indexed, enabled)))));
    }));
  }
}
