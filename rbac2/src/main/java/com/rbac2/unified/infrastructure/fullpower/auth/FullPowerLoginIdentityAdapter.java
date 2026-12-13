package com.rbac2.unified.infrastructure.fullpower.auth;

import com.rbac2.unified.service.fullpower.domain.gateway.LoginIdentityGateway;
import com.rbac2.unified.service.port.auth.gateway.LoginSessionWriter;
import com.rbac2.unified.service.port.auth.gateway.PasswordHasher;
import com.rbac2.unified.service.port.auth.gateway.TokenIssuer;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import lombok.RequiredArgsConstructor;
import org.springframework.context.annotation.Profile;
import org.springframework.stereotype.Component;

/** 通过共享身份设施验证密码、签发令牌以及写入服务端会话。 */
@Component
@Profile("fullpower")
@RequiredArgsConstructor
public class FullPowerLoginIdentityAdapter implements LoginIdentityGateway {
  private final PasswordHasher passwords;
  private final TokenIssuer tokens;
  private final LoginSessionWriter sessions;

  /** 使用系统现有编码器校验当前和历史摘要。 */
  @Override
  public boolean matches(String password, String digest) {
    return passwords.matches(password, digest);
  }

  /** 只在编码器判定旧摘要需要升级时生成新摘要。 */
  @Override
  public Optional<String> upgradedDigest(String verifiedPassword, String digest) {
    return passwords.needsUpgrade(digest) ? Optional.of(passwords.hash(verifiedPassword)) : Optional.empty();
  }

  /** 令牌和服务端会话使用与原有实现一致的签名与有效期。 */
  @Override
  public String openSession(long userId, List<String> audience, Instant expiresAt) {
    String token = tokens.issue(userId, audience, expiresAt);
    sessions.open(token, userId, expiresAt);
    return token;
  }
}
