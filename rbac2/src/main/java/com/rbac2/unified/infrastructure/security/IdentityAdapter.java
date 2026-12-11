package com.rbac2.unified.infrastructure.security;

import com.rbac2.unified.service.port.auth.gateway.PasswordHasher;
import com.rbac2.unified.service.port.auth.gateway.TokenIssuer;
import com.rbac2.unified.service.port.auth.gateway.TokenVerifier;
import com.rbac2.unified.service.port.auth.gateway.VerifiedToken;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import com.rbac2.unified.service.port.auth.gateway.SigningKeys;
import lombok.RequiredArgsConstructor;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.stereotype.Component;

/** 两种业务实现共用的密码摘要、令牌和验签公钥适配器。 */
@Component
@RequiredArgsConstructor
public class IdentityAdapter implements PasswordHasher, TokenIssuer, TokenVerifier, SigningKeys {

  private final JwtTokens tokens;
  private final PasswordEncoder passwords;

  /** 使用共用参数计算密码摘要。 */
  @Override
  public String hash(String rawPassword) {
    return passwords.encode(rawPassword);
  }

  /** 验证账号保存的密码摘要。 */
  @Override
  public boolean matches(String rawPassword, String passwordHash) {
    return passwords.matches(rawPassword, passwordHash);
  }

  /** 迁移历史 Argon2 摘要或更新代价较低的 BCrypt 摘要。 */
  @Override
  public boolean needsUpgrade(String digest) {
    return passwords.upgradeEncoding(digest);
  }

  /** 使用共用 JWT 签发器生成访问令牌。 */
  @Override
  public String issue(long userId, List<String> audience, Instant expiresAt) {
    return tokens.issue(userId, audience, expiresAt);
  }

  /** 使用共用验证器校验签名和签发者，仅把业务需要的声明交给 Service。 */
  @Override
  public VerifiedToken verify(String token) {
    Jwt verified = tokens.verify(token);
    List<String> audience = verified.getAudience();
    return new VerifiedToken(verified.getSubject(), audience == null ? List.of() : audience);
  }

  /** 读取供接入系统验签的公开密钥。 */
  @Override
  public Map<String, Object> publicKeys() {
    return tokens.publicKeys();
  }
}
