package com.rbac.rbac1unified.service.ddd.data;

import com.rbac.rbac1unified.config.JwtTokens;
import com.rbac.rbac1unified.mapper.ApplicationMapper;
import com.rbac.rbac1unified.service.ddd.application.auth.ApplicationRoleCodeReader;
import com.rbac.rbac1unified.service.ddd.application.auth.PasswordHasher;
import com.rbac.rbac1unified.service.ddd.application.auth.TokenIssuer;
import com.rbac.rbac1unified.service.ddd.application.auth.TokenVerifier;
import com.rbac.rbac1unified.service.ddd.application.auth.VerifiedToken;
import java.time.Instant;
import java.util.Collection;
import java.util.List;
import lombok.RequiredArgsConstructor;
import org.springframework.context.annotation.Profile;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.stereotype.Component;

/** DDD 认证端口复用共用的凭据、JWT 和角色码查询设施。 */
@Component
@Profile("ddd")
@RequiredArgsConstructor
class AuthInfrastructureAdapter
    implements PasswordHasher, TokenIssuer, TokenVerifier, ApplicationRoleCodeReader {

  private final JwtTokens tokens;
  private final PasswordEncoder passwords;
  private final ApplicationMapper applications;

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

  /** 从共用数据层读取一个应用下已配置的角色码。 */
  @Override
  public List<String> findCodes(long applicationId, Collection<Long> roleIds) {
    return roleIds.isEmpty() ? List.of() : applications.findRoleCodes(applicationId, roleIds);
  }
}
