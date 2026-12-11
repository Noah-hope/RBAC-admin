package com.rbac2.unified.service.fullpower.application.auth;

import com.rbac2.unified.service.fullpower.domain.auth.ApplicationPrivileges;
import com.rbac2.unified.service.fullpower.application.auth.ReactiveAccessReader.Access;
import com.rbac2.unified.service.fullpower.application.auth.ReactiveAccessReader.Account;
import com.rbac2.unified.service.fullpower.domain.auth.SessionAccess;
import com.rbac2.unified.service.fullpower.domain.role.RoleHierarchy;
import com.rbac2.unified.service.fullpower.domain.role.RoleRepository.Permission;
import com.rbac2.unified.service.port.auth.ReactivePermissionCheckUseCase;
import com.rbac2.unified.service.port.auth.gateway.AuthorizationCache;
import com.rbac2.unified.service.port.auth.query.SessionAccessQuery;
import com.rbac2.unified.service.port.auth.result.CurrentUserResult;
import com.rbac2.unified.service.port.shared.result.ApiCheckResult;
import com.rbac2.unified.service.port.shared.result.PermissionCheckResult;
import java.util.List;
import java.util.function.BiFunction;
import java.util.function.Supplier;
import lombok.RequiredArgsConstructor;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Profile;
import org.springframework.stereotype.Service;
import reactor.core.publisher.Mono;
import reactor.core.scheduler.Schedulers;

/** 在响应式只读事务中执行与 MVC 一致的领域授权判断。 */
@Service
@Profile("fullpower")
@ConditionalOnProperty(name = "rbac.authorization.reactive.enabled", havingValue = "true")
@RequiredArgsConstructor
public class FullPowerReactivePermissionCheckService implements ReactivePermissionCheckUseCase {
  private final ReactiveAccessReader directory;
  private final AuthorizationCache cache;

  /** {@inheritDoc} */
  @Override
  public Mono<CurrentUserResult> current(SessionAccessQuery query) {
    return read(query, (data, privileges) -> {
      privileges.requireLogin(data.app());
      Mono<List<String>> roles = data.app().mappedRoles() ? directory.roleCodes(data.app().id(), privileges.effectiveBusinessRoles())
          : Mono.just(privileges.contributingRoleIds(data.app()));
      return roles.flatMap(items -> cached(data, "current", FullPowerPermissionCheckService.Codes.class,
          () -> new FullPowerPermissionCheckService.Codes(privileges.permissions(data.app()).stream()
              .map(Permission::code).distinct().toList())).map(codes -> {
                Account user = data.account();
                return new CurrentUserResult(Long.toString(user.id()), items, codes.values(), user.name(), user.username(),
                    user.id(), user.department(), privileges.managementRole());
              }));
    });
  }

  /** {@inheritDoc} */
  @Override
  public Mono<PermissionCheckResult> permission(SessionAccessQuery query, String permission) {
    return read(query, (data, privileges) -> privileges.loginAllowed(data.app())
        ? cached(data, "permission", PermissionCheckResult.class, () -> new PermissionCheckResult(
            privileges.permissions(data.app()).stream().anyMatch(item -> item.code().equals(permission))), permission)
        : Mono.just(new PermissionCheckResult(false)));
  }

  /** {@inheritDoc} */
  @Override
  public Mono<ApiCheckResult> api(SessionAccessQuery query, String operation) {
    return read(query, (data, privileges) -> directory.operation(data.app().id(), operation).flatMap(route ->
        privileges.loginAllowed(data.app()) ? cached(data, "api", ApiCheckResult.class,
            () -> new ApiCheckResult(operation, privileges.allows(data.app(), route)), route.id())
            : Mono.just(new ApiCheckResult(operation, false))));
  }

  private <T> Mono<T> read(SessionAccessQuery query, BiFunction<Access, ApplicationPrivileges, Mono<T>> action) {
    return directory.consistent(directory.read(query.token(), query.subject(), () ->
        SessionAccess.application(query.audiences(), query.applicationCode())).flatMap(snapshot ->
            action.apply(snapshot, new ApplicationPrivileges(new RoleHierarchy(snapshot.graph()), snapshot.account().roles()))));
  }

  private <T> Mono<T> cached(Access data, String name, Class<T> type, Supplier<T> load, Object... extra) {
    return Mono.fromCallable(() -> cache.readAtRevision(data.revision(), "fullpower:reactive:" + name,
        type, load, data.account().id(), data.app().id(), extra)).subscribeOn(Schedulers.boundedElastic());
  }
}
