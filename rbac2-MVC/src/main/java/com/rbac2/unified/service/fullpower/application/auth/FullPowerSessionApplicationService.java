package com.rbac2.unified.service.fullpower.application.auth;

import com.rbac2.unified.service.fullpower.domain.model.LoginSession;
import com.rbac2.unified.service.port.auth.SessionUseCase;
import com.rbac2.unified.service.port.auth.command.LoginCommand;
import com.rbac2.unified.service.port.auth.result.AuthenticatedSessionResult;
import com.rbac2.unified.service.port.auth.result.LoginResult;
import java.time.Instant;
import lombok.RequiredArgsConstructor;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** 登录、会话认证及注销的事务入口。 */
@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
@ConditionalOnProperty(name = "app.backend-strategy", havingValue = "fullpower")
public class FullPowerSessionApplicationService implements SessionUseCase {

  private final SessionCatalogService catalog;

  @Value("${app.session.ttl-seconds:3600}")
  private long ttlSeconds;

  /** 校验账号密码后再判断应用资格，明文令牌只用于本次响应。 */
  @Override
  @Transactional
  public LoginResult login(LoginCommand command) {
    Instant expiresAt = Instant.ofEpochSecond(Instant.now().getEpochSecond() + ttlSeconds);
    LoginSession session = catalog.login(command, expiresAt);
    return new LoginResult(session.getIssuedToken().rawToken(), "Bearer", ttlSeconds);
  }

  /** 验签后加载会话、用户和所属应用，校验实时状态。 */
  @Override
  public AuthenticatedSessionResult authenticate(String token) {
    return catalog.authenticate(token);
  }

  /** 仅注销令牌对应的会话。 */
  @Override
  @Transactional
  public void logout(String token) {
    catalog.find(token).ifPresent(LoginSession::logout);
  }
}
