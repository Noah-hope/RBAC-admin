package com.rbac2.unified.service.ddd.auth;

import com.rbac2.unified.service.ddd.application.auth.AuthenticatedSession;
import com.rbac2.unified.service.ddd.application.auth.DddReactiveAccessReader.Snapshot;
import com.rbac2.unified.service.ddd.application.auth.DddReactiveAccessReader;
import com.rbac2.unified.service.ddd.domain.auth.ApplicationAdmission;
import com.rbac2.unified.service.ddd.domain.shared.DomainException;
import com.rbac2.unified.service.ddd.domain.user.User;
import com.rbac2.unified.service.ddd.shared.DddBoundary;
import com.rbac2.unified.service.port.auth.ReactivePermissionCheckUseCase;
import com.rbac2.unified.service.port.auth.gateway.AuthorizationCache;
import com.rbac2.unified.service.port.auth.query.SessionAccessQuery;
import com.rbac2.unified.service.port.auth.result.CurrentUserResult;
import com.rbac2.unified.service.port.shared.result.ApiCheckResult;
import com.rbac2.unified.service.port.shared.result.PermissionCheckResult;
import com.rbac2.unified.service.shared.PermissionCodes;
import java.util.List;
import java.util.Set;
import java.util.function.BiFunction;
import java.util.function.Supplier;
import lombok.RequiredArgsConstructor;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Profile;
import org.springframework.stereotype.Service;
import reactor.core.publisher.Mono;
import reactor.core.scheduler.Schedulers;

/** 组织 DDD 响应式鉴权读取，调用领域规则并返回共享用例结果。 */
@Service
@Profile("ddd & !fullpower")
@ConditionalOnProperty(name = "rbac.authorization.reactive.enabled", havingValue = "true")
@RequiredArgsConstructor
public class DddReactivePermissionChecks implements ReactivePermissionCheckUseCase {
  private final DddReactiveAccessReader data;
  private final AuthorizationCache cache;

  /** {@inheritDoc} */
  @Override
  public Mono<CurrentUserResult> current(SessionAccessQuery query) {
    return secured(query, (snapshot, grants) -> {
      ApplicationAdmission.require(snapshot.app(), snapshot.catalog(), grants);
      return roleCodes(snapshot).flatMap(roles ->
          cached(snapshot, "current", PermissionCodes.class, () -> new PermissionCodes(
              snapshot.catalog().codesIn(snapshot.app().getId(), grants)))
              .map(codes -> {
                User user = snapshot.user();
                return new CurrentUserResult(user.getId().toString(), roles, codes.values(), user.getName(),
                    user.getUsername(), user.getId(), user.getDepartmentId(),
                    user.managementRole(snapshot.hierarchy()).name());
              }));
    });
  }

  /** {@inheritDoc} */
  @Override
  public Mono<PermissionCheckResult> permission(SessionAccessQuery query, String code) {
    return secured(query, (snapshot, grants) -> {
      if (!ApplicationAdmission.allows(snapshot.app(), snapshot.catalog(), grants)) {
        return Mono.just(new PermissionCheckResult(false));
      }
      return cached(snapshot, "permission", PermissionCheckResult.class, () -> new PermissionCheckResult(
          snapshot.catalog().codesIn(snapshot.app().getId(), grants).contains(code)), code);
    });
  }

  /** {@inheritDoc} */
  @Override
  public Mono<ApiCheckResult> api(SessionAccessQuery query, String operation) {
    return secured(query, (snapshot, grants) -> data.api(snapshot.app(), operation).flatMap(api -> {
      if (!ApplicationAdmission.allows(snapshot.app(), snapshot.catalog(), grants)) {
        return Mono.just(new ApiCheckResult(operation, false));
      }
      return cached(snapshot, "api", ApiCheckResult.class,
          () -> new ApiCheckResult(operation, api.allows(grants)), operation);
    }));
  }

  /** 按应用的角色映射设置，返回外部角色码或提供权限的本地角色。 */
  private Mono<List<String>> roleCodes(Snapshot snapshot) {
    User user = snapshot.user();
    long appId = snapshot.app().getId();
    if (snapshot.app().isRoleCodesEnabled()) {
      return data.roleCodes(appId, user.effectiveBusinessRoleIds(snapshot.hierarchy()));
    }
    return Mono.just(user.rolesGrantingPermissionsIn(appId, snapshot.hierarchy(), snapshot.catalog())
        .stream().map(String::valueOf).toList());
  }

  private <T> Mono<T> cached(Snapshot snapshot, String name, Class<T> type, Supplier<T> load, Object... extra) {
    return Mono.fromCallable(() -> cache.readAtRevision(snapshot.revision(), "reactive:" + name,
        type, load, snapshot.user().getId(), snapshot.app().getId(), extra)).subscribeOn(Schedulers.boundedElastic());
  }

  private <T> Mono<T> secured(SessionAccessQuery query, BiFunction<Snapshot, Set<Long>, Mono<T>> read) {
    return data.consistent(data.read(query.token(), query.subject(), () ->
        AuthenticatedSession.applicationContext(query.audiences(), query.applicationCode())).flatMap(snapshot -> {
          Set<Long> grants = snapshot.catalog().activeIds(snapshot.user().effectivePermissionIds(snapshot.hierarchy()));
          return read.apply(snapshot, grants);
        }))
        .onErrorMap(DomainException.class, DddBoundary::managementFailure);
  }
}
