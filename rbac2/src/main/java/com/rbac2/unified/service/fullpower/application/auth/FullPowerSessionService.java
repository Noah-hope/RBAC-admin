package com.rbac2.unified.service.fullpower.application.auth;

import com.rbac2.unified.service.fullpower.domain.auth.LoginAccount.AccessToken;
import com.rbac2.unified.service.fullpower.domain.auth.SessionAccess;
import com.rbac2.unified.service.fullpower.domain.auth.SessionRepository;
import com.rbac2.unified.service.port.auth.SessionUseCase;
import com.rbac2.unified.service.port.auth.command.SignInCommand;
import com.rbac2.unified.service.port.auth.gateway.TokenVerifier;
import com.rbac2.unified.service.port.auth.gateway.VerifiedToken;
import com.rbac2.unified.service.port.auth.result.AuthenticatedSessionResult;
import com.rbac2.unified.service.port.auth.result.LoginResult;
import java.time.Instant;
import java.util.List;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Primary;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** FullPower 登录、会话校验与注销的事务入口。 */
@Service
@Primary
@ConditionalOnProperty(name = "rbac.auth.fullpower.enabled", havingValue = "true")
public class FullPowerSessionService implements SessionUseCase {
  private final LoginCatalogService catalog;
  private final TokenVerifier tokens;
  private final SessionAccess access;

  /** 注入登录目录与共享验签能力，由会话领域对象协调仓储。 */
  public FullPowerSessionService(LoginCatalogService catalog, TokenVerifier tokens, SessionRepository sessions) {
    this.catalog = catalog;
    this.tokens = tokens;
    this.access = new SessionAccess(sessions);
  }

  /** 在一个事务内更新旧密码摘要并登记新会话。 */
  @Override
  @Transactional
  public LoginResult login(SignInCommand request, String address) {
    AccessToken token = catalog.login(request, address);
    return new LoginResult(token.value(), "Bearer", token.expiresIn());
  }

  /** 验签后由领域对象校验令牌主体和服务端会话。 */
  @Override
  @Transactional(readOnly = true)
  public AuthenticatedSessionResult authenticate(String token) {
    VerifiedToken verified = tokens.verify(token);
    return new AuthenticatedSessionResult(access.identify(token, verified.subject(), Instant.now()), verified.audience());
  }

  /** 撤销当前会话。 */
  @Override
  @Transactional
  public void logout(String token) {
    access.logout(token);
  }

  /** 按令牌受众确定目标应用。 */
  @Override
  public String applicationContext(List<String> audience, String applicationCode) {
    return SessionAccess.application(audience, applicationCode);
  }
}
