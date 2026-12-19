package com.rbac2.unified.service.ddd.application.auth;

import com.rbac2.unified.service.ddd.domain.model.BusinessApplication;
import com.rbac2.unified.service.ddd.domain.model.LoginSession;
import com.rbac2.unified.service.ddd.domain.model.PermissionCatalog;
import com.rbac2.unified.service.ddd.domain.model.RoleHierarchy;
import com.rbac2.unified.service.ddd.domain.model.User;
import com.rbac2.unified.service.ddd.domain.repository.BusinessApplicationRepository;
import com.rbac2.unified.service.ddd.domain.repository.LoginSessionRepository;
import com.rbac2.unified.service.ddd.domain.repository.PermissionRepository;
import com.rbac2.unified.service.ddd.domain.repository.RoleRepository;
import com.rbac2.unified.service.ddd.domain.repository.UserRepository;
import com.rbac2.unified.service.port.auth.SessionUseCase;
import com.rbac2.unified.service.port.auth.TokenService;
import com.rbac2.unified.service.port.auth.command.LoginCommand;
import com.rbac2.unified.service.port.auth.result.AuthenticatedSessionResult;
import com.rbac2.unified.service.port.auth.result.LoginResult;
import com.rbac2.unified.service.port.common.PasswordHasher;
import com.rbac2.unified.service.port.error.BusinessException;
import java.time.Instant;
import lombok.RequiredArgsConstructor;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** 登录时由用户判断资格，会话负责认证和注销，应用服务管理事务。 */
@Service
@Transactional(readOnly = true)
@RequiredArgsConstructor
@ConditionalOnProperty(name = "app.backend-strategy", havingValue = "ddd")
public class DddSessionApplicationService implements SessionUseCase {

  private final UserRepository users;
  private final BusinessApplicationRepository applications;
  private final LoginSessionRepository sessions;
  private final RoleRepository roles;
  private final PermissionRepository permissions;
  private final PasswordHasher passwords;
  private final TokenService tokens;

  @Value("${app.session.ttl-seconds:3600}")
  private long ttlSeconds;

  /** 校验账号密码后再判断应用资格，明文令牌只用于本次响应。 */
  @Override
  @Transactional
  public LoginResult login(LoginCommand command) {
    User user = users.findByUsername(command.username())
        .orElseThrow(() -> BusinessException.unauthenticated("账号或密码不正确"));
    BusinessApplication app = applications.findByCode(command.applicationCode()).orElse(null);
    Instant expiresAt = Instant.ofEpochSecond(Instant.now().getEpochSecond() + ttlSeconds);
    RoleHierarchy hierarchy = new RoleHierarchy(roles.findAll());
    PermissionCatalog catalog = PermissionCatalog.forApplications(permissions.findAll(), applications.findAll());
    LoginSession session = user.login(command.password(), app, hierarchy, catalog,
        passwords, tokens, expiresAt);
    sessions.save(session);
    return new LoginResult(session.getIssuedToken().rawToken(), "Bearer", ttlSeconds);
  }

  /** 验签后加载会话、用户和所属应用，校验实时状态。 */
  @Override
  public AuthenticatedSessionResult authenticate(String token) {
    tokens.verifyToken(token);
    LoginSession session = sessions.findByTokenHash(tokens.hashToken(token))
        .orElseThrow(() -> BusinessException.unauthenticated("会话已失效"));
    User user = users.findById(session.getUserId())
        .orElseThrow(() -> BusinessException.unauthenticated("用户不存在"));
    BusinessApplication app = applications.findById(session.getApplicationId())
        .orElseThrow(() -> BusinessException.unauthenticated("应用不可用"));
    Long userId = session.authenticate(Instant.now(), user, app);
    return new AuthenticatedSessionResult(userId, app.getCode());
  }

  /** 仅注销令牌对应的会话。 */
  @Override
  @Transactional
  public void logout(String token) {
    sessions.findByTokenHash(tokens.hashToken(token)).ifPresent(session -> {
      session.logout();
      sessions.delete(session);
    });
  }
}
