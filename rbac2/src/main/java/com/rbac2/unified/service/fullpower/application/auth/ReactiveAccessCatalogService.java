package com.rbac2.unified.service.fullpower.application.auth;

import com.rbac2.unified.service.fullpower.domain.gateway.ReactiveAccessReader;
import com.rbac2.unified.service.fullpower.domain.gateway.ReactiveAuthorizationCache;
import com.rbac2.unified.service.fullpower.domain.model.ReactiveAccountAccess;
import com.rbac2.unified.service.fullpower.domain.model.ReactiveAccountAccess.Account;
import com.rbac2.unified.service.fullpower.domain.model.TokenAudience;
import com.rbac2.unified.service.port.auth.query.SessionAccessQuery;
import com.rbac2.unified.service.port.auth.result.CurrentUserResult;
import com.rbac2.unified.service.port.shared.result.ApiCheckResult;
import com.rbac2.unified.service.port.shared.result.PermissionCheckResult;
import lombok.RequiredArgsConstructor;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Profile;
import org.springframework.stereotype.Service;

/** 为一次 WebFlux 查询装配会话上下文和非阻塞读取端口。 */
@Service
@Profile("fullpower")
@ConditionalOnProperty(name = "rbac.authorization.reactive.enabled", havingValue = "true")
@RequiredArgsConstructor
public class ReactiveAccessCatalogService {
  private final ReactiveAccessReader directory;
  private final ReactiveAuthorizationCache cache;

  /** 绑定本次会话和非阻塞查询端口。 */
  public ReactiveAccountAccess access(SessionAccessQuery query) {
    return new ReactiveAccountAccess(directory, cache, query.token(), query.subject(),
        new TokenAudience(query.audiences()), query.applicationCode());
  }

  /** 映射当前用户。 */
  public CurrentUserResult toResult(ReactiveAccountAccess.Current current) {
    Account user = current.account();
    return new CurrentUserResult(Long.toString(user.id()), current.roles(), current.permissions(), user.name(),
        user.username(), user.id(), user.department(), current.managementRole());
  }

  /** 映射权限检查。 */
  public PermissionCheckResult toResult(boolean allowed) {
    return new PermissionCheckResult(allowed);
  }

  /** 映射接口检查。 */
  public ApiCheckResult toResult(String operation, boolean allowed) {
    return new ApiCheckResult(operation, allowed);
  }
}
