package com.rbac2.unified.infrastructure.security;

import com.nimbusds.jose.JOSEException;
import com.nimbusds.jose.JWSAlgorithm;
import com.nimbusds.jose.JWSHeader;
import com.nimbusds.jose.crypto.MACSigner;
import com.nimbusds.jose.crypto.MACVerifier;
import com.nimbusds.jwt.JWTClaimsSet;
import com.nimbusds.jwt.SignedJWT;
import com.rbac2.unified.service.port.auth.TokenService;
import com.rbac2.unified.service.port.error.BusinessException;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.text.ParseException;
import java.time.Instant;
import java.util.Base64;
import java.util.Date;
import java.util.UUID;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

/** 单应用令牌。每次登录使用独立的令牌编号。 */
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

  @Override
  public IssuedToken issueToken(Long userId, String applicationCode, Instant expiresAt) {
    JWTClaimsSet claims = new JWTClaimsSet.Builder().subject(userId.toString()).audience(applicationCode)
        .jwtID(UUID.randomUUID().toString()).expirationTime(Date.from(expiresAt)).build();
    SignedJWT jwt = new SignedJWT(new JWSHeader(JWSAlgorithm.HS256), claims);
    try {
      jwt.sign(new MACSigner(key));
      String raw = jwt.serialize();
      return new IssuedToken(raw, hashToken(raw));
    } catch (JOSEException error) {
      throw new IllegalStateException("令牌签发失败", error);
    }
  }

  @Override
  public void verifyToken(String rawToken) {
    try {
      SignedJWT jwt = SignedJWT.parse(rawToken);
      if (JWSAlgorithm.HS256.equals(jwt.getHeader().getAlgorithm()) && jwt.verify(new MACVerifier(key))) {
        JWTClaimsSet claims = jwt.getJWTClaimsSet();
        if (claims.getExpirationTime() != null && claims.getExpirationTime().after(new Date())
            && claims.getAudience().size() == 1 && !claims.getAudience().getFirst().isBlank()
            && claims.getSubject() != null && !claims.getSubject().isBlank()) {
          return;
        }
      }
    } catch (ParseException | JOSEException error) {
      throw BusinessException.unauthenticated("令牌无效");
    }
    throw BusinessException.unauthenticated("令牌无效或已过期");
  }

  @Override
  public byte[] hashToken(String rawToken) {
    try {
      return MessageDigest.getInstance("SHA-256").digest(rawToken.getBytes(StandardCharsets.UTF_8));
    } catch (NoSuchAlgorithmException error) {
      throw new IllegalStateException(error);
    }
  }
}
