package com.rbac2.unified.service.ddd.application.auth;

import static com.rbac2.unified.service.shared.ManagementFailure.Reason.APPLICATION_MISMATCH;
import static com.rbac2.unified.service.shared.ManagementFailure.Reason.INVALID_REQUEST;

import com.rbac2.unified.service.ddd.domain.model.ApplicationAdmission;
import com.rbac2.unified.service.ddd.domain.model.BusinessApplication;
import com.rbac2.unified.service.ddd.domain.model.PermissionCatalog;
import com.rbac2.unified.service.ddd.domain.model.User;
import com.rbac2.unified.service.ddd.domain.repository.BusinessApplicationRepository;
import com.rbac2.unified.service.ddd.domain.repository.PermissionRepository;
import com.rbac2.unified.service.ddd.domain.repository.RoleRepository;
import com.rbac2.unified.service.ddd.domain.repository.SessionStore;
import com.rbac2.unified.service.ddd.domain.repository.UserRepository;
import com.rbac2.unified.service.port.auth.SessionUseCase;
import com.rbac2.unified.service.port.auth.command.SignInCommand;
import com.rbac2.unified.service.port.auth.gateway.LoginAttemptGuard;
import com.rbac2.unified.service.port.auth.gateway.PasswordHasher;
import com.rbac2.unified.service.port.auth.gateway.TokenIssuer;
import com.rbac2.unified.service.port.auth.gateway.TokenVerifier;
import com.rbac2.unified.service.port.auth.gateway.VerifiedToken;
import com.rbac2.unified.service.port.auth.result.AuthenticatedSessionResult;
import com.rbac2.unified.service.port.auth.result.LoginResult;
import com.rbac2.unified.service.shared.AuthenticationFailure;
import com.rbac2.unified.service.shared.ManagementFailure;
import com.rbac2.unified.service.shared.SessionUser;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import lombok.RequiredArgsConstructor;
import org.springframework.context.annotation.Profile;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * 统一登录、会话认证、退出及目标应用选择。
 *
 * <p>本系统是统一身份认证的提供方：验证账号密码后签发 RS256 令牌，会话表只保存令牌摘要；
 * 退出只撤销当前令牌对应的会话。
 */
@Service
@Profile("ddd")
@RequiredArgsConstructor
public class DddSessionService implements SessionUseCase {

  /** 令牌和会话的有效期。 */
  private static final Duration SESSION_LIFETIME = Duration.ofHours(2);

  /** 返回给客户端的令牌类型。 */
  private static final String TOKEN_TYPE = "Bearer";

  private final TokenVerifier verifier;
  private final UserRepository users;
  private final BusinessApplicationRepository applications;
  private final RoleRepository roles;
  private final PermissionRepository permissions;

  private final SessionStore sessions;
  private final PasswordHasher passwords;
  private final TokenIssuer tokens;
  private final LoginAttemptGuard loginAttempts;

  /**
   * 验证账号密码并签发访问令牌。
   *
   * <p>先检查来源限流、凭据和账号状态。所有目标应用都已登记、互不重复且允许登录时才签发令牌。
   *
   * @param command 登录凭据与目标应用
   * @param address 来源地址，用于登录限流
   * @return 访问令牌、令牌类型和有效期
   */
  @Override
  @Transactional
  public LoginResult login(SignInCommand command, String address) {
    loginAttempts.requireAvailable(address);
    User user = users.findByUsername(command.username()).orElse(null);
    if (user == null || !passwords.matches(command.password(), user.getPasswordHash())) {
      loginAttempts.recordFailure(address);
      throw new AuthenticationFailure(AuthenticationFailure.Reason.UNAUTHENTICATED);
    }
    if (!user.isActive()) {
      throw new AuthenticationFailure(AuthenticationFailure.Reason.ACCOUNT_DISABLED);
    }
    List<BusinessApplication> selected = command.systems().stream()
        .map(applications::findByCode).flatMap(Optional::stream).toList();
    ApplicationAdmission.requireSelection(command.systems(), selected);
    PermissionCatalog catalog = permissions.loadCatalog();
    Set<Long> grants = user.effectivePermissionIds(roles.loadHierarchy());
    for (BusinessApplication application : selected) {
      ApplicationAdmission.require(application, catalog, grants);
    }
    if (passwords.needsUpgrade(user.getPasswordHash())) {
      user.upgradePassword(passwords.hash(command.password()));
      users.save(user);
    }
    Instant expiresAt = Instant.now().plus(SESSION_LIFETIME);
    String token = tokens.issue(user.getId(), command.systems(), expiresAt);
    sessions.open(token, user.getId(), expiresAt);
    loginAttempts.recordSuccess(address);
    return new LoginResult(token, TOKEN_TYPE, SESSION_LIFETIME.toSeconds());
  }

  /** 退出：只撤销当前令牌对应的会话，同一用户的其他令牌继续有效。 */
  @Override
  @Transactional
  public void logout(String token) {
    if (!sessions.revoke(token)) {
      throw new AuthenticationFailure(AuthenticationFailure.Reason.UNAUTHENTICATED);
    }
  }

  /** 校验令牌、活动会话和账号，返回共享身份。 */
  @Override
  @Transactional(readOnly = true)
  public AuthenticatedSessionResult authenticate(String token) {
    VerifiedToken verified = verifier.verify(token);
    Long userId = sessions.findActiveUserId(token)
        .orElseThrow(() -> new AuthenticationFailure(AuthenticationFailure.Reason.UNAUTHENTICATED));
    User user = users.findById(userId).filter(User::isActive)
        .orElseThrow(() -> new AuthenticationFailure(AuthenticationFailure.Reason.UNAUTHENTICATED));
    if (!Long.toString(user.getId()).equals(verified.subject())) {
      throw new AuthenticationFailure(AuthenticationFailure.Reason.UNAUTHENTICATED);
    }
    SessionUser actor = new SessionUser(
        user.getId(),
        user.getUsername(),
        user.getName(),
        user.getDepartmentId(),
        user.managementRole(roles.loadHierarchy()).name());
    return new AuthenticatedSessionResult(actor, verified.audience());
  }

  /** 解析令牌允许访问的目标应用。 */
  @Override
  public String applicationContext(List<String> audience, String applicationCode) {
    return selectApplication(audience, applicationCode);
  }

  /** 同步和响应式鉴权按相同规则从令牌受众选择应用。 */
  static String selectApplication(List<String> audience, String requestedCode) {
    String code = requestedCode;
    if (code == null) {
      if (audience.size() != 1) throw new ManagementFailure(INVALID_REQUEST, "请指定目标应用。");
      code = audience.getFirst();
    }
    if (!audience.contains(code))
      throw new ManagementFailure(APPLICATION_MISMATCH, "令牌不适用于该应用。");
    return code;
  }
}
