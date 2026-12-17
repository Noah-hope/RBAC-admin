package com.rbac2.unified.service.fullpower.domain.model;

import com.rbac2.unified.service.fullpower.domain.collaboration.LoginSessionDependencies;
import com.rbac2.unified.service.port.auth.TokenService;
import com.rbac2.unified.service.port.error.BusinessException;
import java.time.Instant;
import lombok.AccessLevel;
import lombok.RequiredArgsConstructor;
import lombok.Getter;

/** 登录会话聚合根。 */
@Getter
@RequiredArgsConstructor(access = AccessLevel.PRIVATE)
public final class LoginSession {
  private final byte[] tokenHash;
  private final Long userId;
  private final Long applicationId;
  private final Instant expiresAt;
  private transient TokenService.IssuedToken issuedToken;
  private boolean loggedOut;

  @Getter(AccessLevel.NONE)
  private transient LoginSessionDependencies dependencies;

  /** 由目录注入本次调用使用的协作者。 */
  public LoginSession attach(LoginSessionDependencies dependencies) {
    this.dependencies = dependencies;
    return this;
  }

  /** 从持久化状态恢复。 */
  public static LoginSession restore(
      byte[] tokenHash,
      Long userId,
      Long applicationId,
      Instant expiresAt) {
    return new LoginSession(
        tokenHash.clone(), userId, applicationId, expiresAt);
  }

  /** 仅新建会话携带签发结果，持久化时只保存摘要。 */
  public static LoginSession create(TokenService.IssuedToken token, Long userId, Long appId, Instant expiry) {
    LoginSession session = restore(token.tokenHash(), userId, appId, expiry);
    session.issuedToken = token;
    return session;
  }

  /** 返回摘要的独立副本。 */
  public byte[] getTokenHash() {
    return tokenHash.clone();
  }

  /** 到期时刻起失效。 */
  public boolean isExpired(Instant now) {
    return !expiresAt.isAfter(now);
  }

  /** 签名校验和摘要查询后核对会话、用户和应用。 */
  public Long authenticate(Instant now, User user, BusinessApplication app) {
    if (loggedOut || isExpired(now) || !user.isActive() || !app.isActive()
        || !userId.equals(user.getId()) || !applicationId.equals(app.getId())) {
      throw BusinessException.unauthenticated("会话无效");
    }
    return userId;
  }

  /** 只注销本次登录。 */
  public void logout() {
    dependencies.sessions().delete(this);
    loggedOut = true;
    issuedToken = null;
  }
}
