package com.rbac2.unified.service.fullpower.domain.auth;

import com.rbac2.unified.service.fullpower.domain.auth.SessionRepository.Account;
import com.rbac2.unified.service.fullpower.domain.auth.SessionRepository.Session;
import com.rbac2.unified.service.shared.AuthenticationFailure;
import com.rbac2.unified.service.shared.ManagementFailure;
import com.rbac2.unified.service.shared.SessionUser;
import java.time.Instant;
import java.util.List;
import lombok.RequiredArgsConstructor;
import static com.rbac2.unified.service.shared.AuthenticationFailure.Reason.UNAUTHENTICATED;
import static com.rbac2.unified.service.shared.ManagementFailure.Reason.APPLICATION_MISMATCH;
import static com.rbac2.unified.service.shared.ManagementFailure.Reason.INVALID_REQUEST;

/** 会话访问负责核对已验签令牌的主体，并确定请求的应用范围。 */
@RequiredArgsConstructor
public final class SessionAccess {
  private final SessionRepository sessions;

  /** 令牌主体必须与可用服务端会话的账号一致。 */
  public SessionUser identify(String token, String subject, Instant now) {
    Session session = sessions.find(token, now)
        .filter(candidate -> Long.toString(candidate.userId()).equals(subject))
        .orElseThrow(() -> new AuthenticationFailure(UNAUTHENTICATED));
    Account account = session.account();
    return new SessionUser(session.userId(), account.username(), account.name(), account.departmentId(),
        managementRole(account));
  }

  /** 当前会话只能撤销一次。 */
  public void logout(String token) {
    if (!sessions.revoke(token)) {
      throw new AuthenticationFailure(UNAUTHENTICATED);
    }
  }

  /** 多个受众须明确目标应用，目标必须在令牌受众内。 */
  public static String application(List<String> audience, String code) {
    if (code == null) {
      if (audience.size() != 1) {
        throw new ManagementFailure(INVALID_REQUEST, "请指定目标应用。");
      }
      return audience.getFirst();
    }
    if (!audience.contains(code)) {
      throw new ManagementFailure(APPLICATION_MISMATCH, "令牌不适用于该应用。");
    }
    return code;
  }

  private String managementRole(Account account) {
    if (account.managementRoles().contains("TOTAL_ADMIN")) {
      return "TOTAL_ADMIN";
    }
    return account.managementRoles().contains("DEPARTMENT_ADMIN") ? "DEPARTMENT_ADMIN" : "NONE";
  }
}
