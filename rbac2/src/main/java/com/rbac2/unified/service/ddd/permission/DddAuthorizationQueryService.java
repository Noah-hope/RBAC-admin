package com.rbac2.unified.service.ddd.permission;

import com.rbac2.unified.service.ddd.application.auth.AuthorizationDetailsQuery;
import com.rbac2.unified.service.port.permission.AuthorizationQueryUseCase;
import com.rbac2.unified.service.port.permission.result.AuthorizationResult;
import com.rbac2.unified.service.shared.SessionUser;
import lombok.RequiredArgsConstructor;
import org.springframework.context.annotation.Profile;
import org.springframework.stereotype.Service;
import static com.rbac2.unified.service.ddd.shared.DddBoundary.call;
import static com.rbac2.unified.service.ddd.shared.DddBoundary.operator;

/** DDD 授权详情接口适配器。 */
@Service
@Profile("ddd")
@RequiredArgsConstructor
public class DddAuthorizationQueryService implements AuthorizationQueryUseCase {
  private final AuthorizationDetailsQuery query;

  @Override
  public AuthorizationResult.UserDetails user(SessionUser actor, long userId) {
    return call(() -> query.user(operator(actor), userId));
  }
}
