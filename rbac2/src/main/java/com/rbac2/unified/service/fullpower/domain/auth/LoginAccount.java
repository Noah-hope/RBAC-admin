package com.rbac2.unified.service.fullpower.domain.auth;

import static com.rbac2.unified.service.shared.AuthenticationFailure.Reason.ACCOUNT_DISABLED;
import static com.rbac2.unified.service.shared.AuthenticationFailure.Reason.UNAUTHENTICATED;
import static com.rbac2.unified.service.shared.ManagementFailure.Reason.APPLICATION_DISABLED;
import static com.rbac2.unified.service.shared.ManagementFailure.Reason.APPLICATION_LOGIN_FORBIDDEN;
import static com.rbac2.unified.service.shared.ManagementFailure.Reason.INVALID_REQUEST;

import com.rbac2.unified.service.fullpower.domain.auth.LoginApplicationGateway.Application;
import com.rbac2.unified.service.port.auth.gateway.LoginAttemptGuard;
import com.rbac2.unified.service.shared.AuthenticationFailure;
import com.rbac2.unified.service.shared.ManagementFailure;
import java.time.Duration;
import java.time.Instant;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import lombok.RequiredArgsConstructor;

/** 登录账号协调凭据、应用登录权和会话，统一执行业务校验顺序。 */
@RequiredArgsConstructor
public final class LoginAccount {
  private static final Duration SESSION_LIFETIME = Duration.ofHours(2);

  private final String username;
  private final LoginAccountRepository accounts;
  private final LoginApplicationGateway applications;
  private final LoginIdentityGateway identity;
  private final LoginAttemptGuard attempts;

  /** 一次登录读取的账号凭据及状态。 */
  public record Credentials(long userId, String passwordDigest, boolean active) {}

  /** 已签发并登记的访问令牌及有效期。 */
  public record AccessToken(String value, long expiresIn) {}

  /** 密码正确且所有目标应用都准入后，升级旧摘要并签发令牌。 */
  public AccessToken login(String password, List<String> systems, String address) {
    attempts.requireAvailable(address);
    Credentials credentials = accounts.findByUsername(username)
        .filter(account -> identity.matches(password, account.passwordDigest()))
        .orElseThrow(() -> {
          attempts.recordFailure(address);
          return new AuthenticationFailure(UNAUTHENTICATED);
        });
    List<Long> directRoles = accounts.verifiedRoleIds(credentials.userId());
    if (!credentials.active()) {
      throw new AuthenticationFailure(ACCOUNT_DISABLED);
    }
    requireApplicationAccess(systems, directRoles);
    identity.upgradedDigest(password, credentials.passwordDigest())
        .ifPresent(digest -> accounts.upgradePassword(credentials.userId(), digest));
    String token = identity.openSession(
        credentials.userId(), systems, Instant.now().plus(SESSION_LIFETIME));
    attempts.recordSuccess(address);
    return new AccessToken(token, SESSION_LIFETIME.toSeconds());
  }

  /** 先确定所有应用已登记，再依请求顺序检查状态和登录权。 */
  private void requireApplicationAccess(List<String> systems, List<Long> directRoles) {
    if (new HashSet<>(systems).size() != systems.size()) {
      throw invalidSelection();
    }
    List<Application> selected = systems.stream()
        .map(code -> applications.findByCode(code).orElseThrow(this::invalidSelection)).toList();
    Set<Long> allowed = applications.allowedApplicationIds(directRoles);
    for (Application app : selected) {
      if (!app.active()) {
        throw new ManagementFailure(APPLICATION_DISABLED, "该应用已停用。");
      }
      if (!allowed.contains(app.id())) {
        throw new ManagementFailure(APPLICATION_LOGIN_FORBIDDEN, "当前账号没有该应用的登录权。");
      }
    }
  }

  private ManagementFailure invalidSelection() {
    return new ManagementFailure(INVALID_REQUEST, "请选择已登记的应用。");
  }
}
