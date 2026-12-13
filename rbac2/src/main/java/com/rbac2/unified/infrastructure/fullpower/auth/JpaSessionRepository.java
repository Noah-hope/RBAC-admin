package com.rbac2.unified.infrastructure.fullpower.auth;

import com.rbac2.unified.infrastructure.persistence.entity.UserAccount;
import com.rbac2.unified.infrastructure.persistence.mapper.RoleMapper;
import com.rbac2.unified.infrastructure.persistence.mapper.SessionMapper;
import com.rbac2.unified.infrastructure.persistence.mapper.UserMapper;
import com.rbac2.unified.infrastructure.security.AuthorizationIntegrity;
import com.rbac2.unified.infrastructure.security.DataProtection;
import com.rbac2.unified.infrastructure.security.TokenHash;
import com.rbac2.unified.service.fullpower.domain.model.SessionAccess.Account;
import com.rbac2.unified.service.fullpower.domain.model.SessionAccess.Session;
import com.rbac2.unified.service.fullpower.domain.repository.SessionRepository;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.Optional;
import lombok.RequiredArgsConstructor;
import org.springframework.context.annotation.Profile;
import org.springframework.stereotype.Repository;

/** 使用共享会话摘要、账号资料及授权完整性设施。 */
@Repository
@Profile("fullpower")
@RequiredArgsConstructor
public class JpaSessionRepository implements SessionRepository {
  private final SessionMapper sessions;
  private final UserMapper users;
  private final RoleMapper roles;
  private final DataProtection protection;
  private final AuthorizationIntegrity integrity;

  /** 按摘要查找未过期会话，读取可用账号并验证受保护字段。 */
  @Override
  public Optional<Session> find(String token, Instant now) {
    return sessions.findById(TokenHash.sha256(token))
        .filter(row -> row.getExpiresAt().toInstant(ZoneOffset.UTC).isAfter(now))
        .flatMap(row -> users.findById(row.getUserId())
            .filter(user -> UserAccount.ACTIVE.equals(user.getStatus()) && user.getDeletedAt() == null)
            .map(user -> toSession(row.getExpiresAt().toInstant(ZoneOffset.UTC), user)));
  }

  /** 删除当前令牌的摘要行。 */
  @Override
  public boolean revoke(String token) {
    return sessions.revoke(TokenHash.sha256(token)) > 0;
  }

  private Session toSession(Instant expiresAt, UserAccount user) {
    integrity.verifyUser(user);
    Account account = new Account(user.getUsername(), protection.name(user), user.getDepartmentId(),
        roles.findManagementRoles(user.getId()));
    return new Session(user.getId(), expiresAt, account);
  }
}
