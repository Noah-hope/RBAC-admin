package com.rbac2.unified.service.fullpower.application.auth;

import com.rbac2.unified.service.port.auth.ReactivePermissionCheckUseCase;
import com.rbac2.unified.service.port.auth.query.SessionAccessQuery;
import com.rbac2.unified.service.port.auth.result.CurrentUserResult;
import com.rbac2.unified.service.port.shared.result.ApiCheckResult;
import com.rbac2.unified.service.port.shared.result.PermissionCheckResult;
import lombok.RequiredArgsConstructor;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Primary;
import org.springframework.context.annotation.Profile;
import org.springframework.stereotype.Service;
import reactor.core.publisher.Mono;

/** 在响应式只读事务中执行与 MVC 一致的领域授权判断。 */
@Service
@Primary
@Profile("fullpower")
@ConditionalOnProperty(name = "rbac.authorization.reactive.enabled", havingValue = "true")
@RequiredArgsConstructor
public class FullPowerReactivePermissionCheckService implements ReactivePermissionCheckUseCase {
  private final ReactiveAccessCatalogService catalog;

  /** 转发当前会话的非阻塞鉴权请求。 */
  @Override
  public Mono<CurrentUserResult> current(SessionAccessQuery query) {
    return catalog.access(query).current().map(catalog::toResult);
  }

  /** 转发当前会话的非阻塞鉴权请求。 */
  @Override
  public Mono<PermissionCheckResult> permission(SessionAccessQuery query, String permission) {
    return catalog.access(query).permission(permission).map(catalog::toResult);
  }

  /** 转发当前会话的非阻塞鉴权请求。 */
  @Override
  public Mono<ApiCheckResult> api(SessionAccessQuery query, String operation) {
    return catalog.access(query).api(operation).map(allowed -> catalog.toResult(operation, allowed));
  }
}
