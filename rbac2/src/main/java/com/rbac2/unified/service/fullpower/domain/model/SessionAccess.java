package com.rbac2.unified.service.fullpower.domain.model;

import static com.rbac2.unified.service.shared.AuthenticationFailure.Reason.UNAUTHENTICATED;

import com.rbac2.unified.service.fullpower.domain.repository.SessionRepository;
import com.rbac2.unified.service.port.auth.gateway.TokenVerifier;
import com.rbac2.unified.service.port.auth.gateway.VerifiedToken;
import com.rbac2.unified.service.shared.AuthenticationFailure;
import com.rbac2.unified.service.shared.SessionUser;
import java.time.Instant;
import java.util.List;
import lombok.RequiredArgsConstructor;

/** 会话访问负责核对已验签令牌的主体，并确定请求的应用范围。 */
@RequiredArgsConstructor
public final class SessionAccess {
  private final SessionRepository sessions;
  private final TokenVerifier tokens;

  /** 验签后的操作者身份与令牌受众。 */
  public record Identity(SessionUser actor, List<String> audience) {}

  /** 先验签，再核对服务端会话及账号。 */
  public Identity authenticate(String token) {
    VerifiedToken verified = tokens.verify(token);
    return new Identity(identify(token, verified.subject(), Instant.now()), verified.audience());
  }

  /** 令牌主体必须与可用服务端会话的账号一致。 */
  private SessionUser identify(String token, String subject, Instant now) {
    Session session = sessions.find(token, now)
        .filter(candidate -> Long.toString(candidate.userId()).equals(subject))
        .orElseThrow(() -> new AuthenticationFailure(UNAUTHENTICATED));
    Account account = session.account();
    return new SessionUser(
        session.userId(),
        account.username(),
        account.name(),
        account.departmentId(),
        managementRole(account));
  }

  /** 当前会话只能撤销一次。 */
  public void logout(String token) {
    if (!sessions.revoke(token)) {
      throw new AuthenticationFailure(UNAUTHENTICATED);
    }
  }

  private String managementRole(Account account) {
    if (account.managementRoles().contains("TOTAL_ADMIN")) {
      return "TOTAL_ADMIN";
    }
    return account.managementRoles().contains("DEPARTMENT_ADMIN") ? "DEPARTMENT_ADMIN" : "NONE";
  }

  /** 当前会话与所属账号，用于校验有效期、身份和管理角色。 */
  public record Session(long userId, Instant expiresAt, Account account) {}

  /** 读取会话所需的账号状态及受保护身份。 */
  public record Account(String username, String name, Long departmentId, List<String> managementRoles) {}
}
