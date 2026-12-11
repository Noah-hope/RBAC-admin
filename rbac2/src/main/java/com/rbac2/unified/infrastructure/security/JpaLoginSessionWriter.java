package com.rbac2.unified.infrastructure.security;

import com.rbac2.unified.infrastructure.persistence.entity.LoginSession;
import com.rbac2.unified.infrastructure.persistence.mapper.SessionMapper;
import com.rbac2.unified.service.port.auth.gateway.LoginSessionWriter;
import java.time.Instant;
import java.time.LocalDateTime;
import java.time.ZoneOffset;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

/** 所有登录实现使用同一种会话摘要与 UTC 有效期。 */
@Component
@RequiredArgsConstructor
public class JpaLoginSessionWriter implements LoginSessionWriter {
  private final SessionMapper sessions;

  /** 将摘要、用户 ID 和有效期写入调用方的登录事务。 */
  @Override
  public void open(String token, long userId, Instant expiresAt) {
    LoginSession session = new LoginSession();
    session.setTokenHash(TokenHash.sha256(token));
    session.setUserId(userId);
    session.setExpiresAt(LocalDateTime.ofInstant(expiresAt, ZoneOffset.UTC));
    sessions.save(session);
  }
}
