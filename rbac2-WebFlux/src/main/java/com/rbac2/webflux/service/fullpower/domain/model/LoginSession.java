package com.rbac2.webflux.service.fullpower.domain.model;

import com.rbac2.webflux.service.fullpower.domain.collaboration.LoginSessionDependencies;
import com.rbac2.webflux.service.port.auth.TokenService.VerifiedToken;
import com.rbac2.webflux.service.port.error.BusinessException;
import java.time.Instant;
import lombok.Getter;
import lombok.RequiredArgsConstructor;
import reactor.core.publisher.Mono;

/** 按令牌摘要定位的单应用会话，每次请求都重新核对主体和应用。 */
@RequiredArgsConstructor
public final class LoginSession {
  @Getter
  private final Long userId;
  private final Long applicationId;
  private final Instant expiresAt;
  private LoginSessionDependencies dependencies;

  /** 【GRASP 13.4 低耦合】会话通过两个仓储接口读取用户和应用，数据行的查询和转换由各自的适配器负责。 */
  public LoginSession attach(LoginSessionDependencies dependencies) {
    this.dependencies = dependencies;
    return this;
  }

  /** 校验数据库到期时间、账号与应用状态，以及签名声明与会话的归属。 */
  public Mono<BusinessApplication> authenticate(VerifiedToken token, Instant now) {
    if (!expiresAt.isAfter(now) || !userId.toString().equals(token.subject())) {
      return Mono.error(BusinessException.unauthenticated("会话无效"));
    }
    return dependencies.users().findById(userId)
        .switchIfEmpty(Mono.error(BusinessException.unauthenticated("用户不存在")))
        .flatMap(user -> loadApplication()
            .filter(app -> matchesSession(user, app, token)))
        .switchIfEmpty(Mono.error(BusinessException.unauthenticated("会话无效")));
  }

  private Mono<BusinessApplication> loadApplication() {
    return dependencies.applications().findById(applicationId)
        .switchIfEmpty(Mono.error(BusinessException.unauthenticated("应用不可用")));
  }

  /** 用户和应用均须启用，且会话归属与令牌声明一致。 */
  private boolean matchesSession(User user, BusinessApplication app, VerifiedToken token) {
    return user.isActive()
        && userId.equals(user.getId())
        && app.isActive()
        && applicationId.equals(app.id())
        && token.audience().equals(app.code());
  }
}
