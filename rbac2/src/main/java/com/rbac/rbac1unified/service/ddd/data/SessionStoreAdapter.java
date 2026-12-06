package com.rbac.rbac1unified.service.ddd.data;

import com.rbac.rbac1unified.service.ddd.application.auth.SessionStore;
import com.rbac.rbac1unified.mapper.SessionMapper;
import com.rbac.rbac1unified.entity.LoginSession;
import com.rbac.rbac1unified.config.TokenHash;
import java.time.Instant;
import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.util.Optional;
import lombok.RequiredArgsConstructor;
import org.springframework.context.annotation.Profile;
import org.springframework.stereotype.Component;

/** 共用会话表的应用层适配：sys_session 只保存令牌的 SHA-256 摘要，过期时间按 UTC 保存。 */
@Component
@Profile("ddd")
@RequiredArgsConstructor
public class SessionStoreAdapter implements SessionStore {
  private final SessionMapper sessions;

  /** 保存令牌摘要、用户 ID 和 UTC 过期时间。 */
  @Override
  public void open(String token, long userId, Instant expiresAt) {
    LoginSession session = new LoginSession();
    session.setTokenHash(TokenHash.sha256(token));
    session.setUserId(userId);
    session.setExpiresAt(LocalDateTime.ofInstant(expiresAt, ZoneOffset.UTC));
    sessions.save(session);
  }

  /** 按令牌的 SHA-256 摘要查找会话，只返回尚未过期（按 UTC 比较）会话的用户 ID。 */
  @Override
  public Optional<Long> findActiveUserId(String token) {
    return sessions
        .findById(TokenHash.sha256(token))
        .filter(session -> session.getExpiresAt().isAfter(LocalDateTime.now(ZoneOffset.UTC)))
        .map(LoginSession::getUserId);
  }

  /** 删除令牌摘要对应的会话。 */
  @Override
  public boolean revoke(String token) {
    return sessions.revoke(TokenHash.sha256(token)) > 0;
  }

  /** 删除用户的全部会话。 */
  @Override
  public void revokeAllOf(long userId) {
    sessions.revokeAllForUser(userId);
  }
}
