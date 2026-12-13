package com.rbac2.unified.service.fullpower.application.auth;

import com.rbac2.unified.service.fullpower.domain.model.SessionAccess;
import com.rbac2.unified.service.fullpower.domain.model.TokenAudience;
import com.rbac2.unified.service.fullpower.domain.model.User.AccessToken;
import com.rbac2.unified.service.fullpower.domain.repository.SessionRepository;
import com.rbac2.unified.service.port.auth.gateway.TokenVerifier;
import com.rbac2.unified.service.port.auth.result.AuthenticatedSessionResult;
import com.rbac2.unified.service.port.auth.result.LoginResult;
import java.util.List;
import lombok.RequiredArgsConstructor;
import org.springframework.context.annotation.Profile;
import org.springframework.stereotype.Service;

/** FullPower 会话目录服务，只负责装配会话与受众领域对象及结果映射，不依赖其他 CatalogService。 */
@Service
@RequiredArgsConstructor
@Profile("fullpower")
public class SessionCatalogService {
  private static final String TOKEN_TYPE = "Bearer";

  private final TokenVerifier tokens;
  private final SessionRepository sessions;

  /** 将登录生成的领域令牌映射为共享登录结果。 */
  public LoginResult toLoginResult(AccessToken token) {
    return new LoginResult(token.value(), TOKEN_TYPE, token.expiresIn());
  }

  /** 将领域会话身份映射为共享认证结果。 */
  public AuthenticatedSessionResult toSessionResult(SessionAccess.Identity identity) {
    return new AuthenticatedSessionResult(identity.actor(), identity.audience());
  }

  /** 装配会话访问对象。 */
  public SessionAccess session() {
    return new SessionAccess(sessions, tokens);
  }

  /** 装配令牌受众值对象。 */
  public TokenAudience audience(List<String> applications) {
    return new TokenAudience(applications);
  }
}
