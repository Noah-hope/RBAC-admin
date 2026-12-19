package com.rbac2.webflux.infrastructure.security;

import com.nimbusds.jose.JOSEException;
import com.nimbusds.jose.JWSAlgorithm;
import com.nimbusds.jose.crypto.MACVerifier;
import com.nimbusds.jwt.JWTClaimsSet;
import com.nimbusds.jwt.SignedJWT;
import com.rbac2.webflux.service.port.auth.TokenService;
import com.rbac2.webflux.service.port.error.BusinessException;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.text.ParseException;
import java.util.Base64;
import java.util.Date;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

/** 验证 MVC 签发的 HS256 令牌并计算会话索引。 */
@Component
public final class JwtTokenAdapter implements TokenService {
  private final byte[] key;

  /** 使用独立的 Base64 签名密钥。 */
  public JwtTokenAdapter(
      @Value("${rbac.jwt-key}")
      String secret) {
    key = Base64.getDecoder().decode(secret);
    if (key.length < 32) {
      throw new IllegalArgumentException("令牌签名密钥至少 32 字节");
    }
  }

  /** 与 MVC 使用相同的单应用声明和有效期语义。 */
  @Override
  public VerifiedToken verify(String rawToken) {
    try {
      SignedJWT jwt = SignedJWT.parse(rawToken);
      if (JWSAlgorithm.HS256.equals(jwt.getHeader().getAlgorithm()) && jwt.verify(new MACVerifier(key))) {
        JWTClaimsSet claims = jwt.getJWTClaimsSet();
        if (claims.getExpirationTime() != null && claims.getExpirationTime().after(new Date())
            && claims.getAudience().size() == 1 && claims.getAudience().getFirst() != null
            && !claims.getAudience().getFirst().isBlank()
            && claims.getSubject() != null && !claims.getSubject().isBlank()) {
          return new VerifiedToken(hashToken(rawToken), claims.getSubject(), claims.getAudience().getFirst());
        }
      }
    } catch (ParseException | JOSEException error) {
      throw BusinessException.unauthenticated("令牌无效");
    }
    throw BusinessException.unauthenticated("令牌无效或已过期");
  }

  /** 用二进制摘要查找会话，不存储原始令牌。 */
  private byte[] hashToken(String rawToken) {
    try {
      return MessageDigest.getInstance("SHA-256").digest(rawToken.getBytes(StandardCharsets.UTF_8));
    } catch (NoSuchAlgorithmException error) {
      throw new IllegalStateException(error);
    }
  }
}
