package com.rbac2.unified.service.fullpower.application.auth;

import com.rbac2.unified.service.fullpower.domain.collaboration.LoginSessionDependencies;
import com.rbac2.unified.service.fullpower.domain.collaboration.UserDependencies;
import com.rbac2.unified.service.fullpower.domain.model.BusinessApplication;
import com.rbac2.unified.service.fullpower.domain.model.LoginSession;
import com.rbac2.unified.service.fullpower.domain.model.PermissionCatalog;
import com.rbac2.unified.service.fullpower.domain.model.RoleHierarchy;
import com.rbac2.unified.service.fullpower.domain.model.User;
import com.rbac2.unified.service.fullpower.domain.repository.BusinessApplicationRepository;
import com.rbac2.unified.service.fullpower.domain.repository.PermissionRepository;
import com.rbac2.unified.service.port.auth.command.LoginCommand;
import com.rbac2.unified.service.port.auth.result.AuthenticatedSessionResult;
import com.rbac2.unified.service.port.error.BusinessException;
import java.time.Instant;
import java.util.Optional;
import lombok.RequiredArgsConstructor;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Service;

/** 按登录账号或令牌装配用户与会话。 */
@Service
@RequiredArgsConstructor
@ConditionalOnProperty(name = "app.backend-strategy", havingValue = "fullpower")
public class SessionCatalogService {

  private final UserDependencies userDependencies;
  private final LoginSessionDependencies sessionDependencies;
  private final BusinessApplicationRepository applications;
  private final PermissionRepository permissions;

  /** 交由用户先核对密码，目标应用缺失与无登录权限采用同一拒绝语义。 */
  public LoginSession login(LoginCommand command, Instant expiry) {
    User user = userDependencies.users().findByUsername(command.username())
        .orElseThrow(() -> BusinessException.unauthenticated("账号或密码不正确")).attach(userDependencies);
    BusinessApplication app = applications.findByCode(command.applicationCode()).orElse(null);
    RoleHierarchy roles = new RoleHierarchy(userDependencies.roles().findAll());
    PermissionCatalog catalog = PermissionCatalog.forApplications(permissions.findAll(), applications.findAll());
    return user.login(command.password(), app, roles, catalog, expiry).attach(sessionDependencies);
  }

  /** 校验令牌后装配会话关联的用户和应用。 */
  public AuthenticatedSessionResult authenticate(String token) {
    userDependencies.tokens().verifyToken(token);
    LoginSession session = find(token).orElseThrow(() -> BusinessException.unauthenticated("会话已失效"));
    User user = userDependencies.users().findById(session.getUserId())
        .orElseThrow(() -> BusinessException.unauthenticated("用户不存在"));
    BusinessApplication app = applications.findById(session.getApplicationId())
        .orElseThrow(() -> BusinessException.unauthenticated("应用不可用"));
    Long userId = session.authenticate(Instant.now(), user, app);
    return new AuthenticatedSessionResult(userId, app.getCode());
  }

  /** 注销不存在的会话时无需写入。 */
  public Optional<LoginSession> find(String token) {
    return sessionDependencies.sessions().findByTokenHash(userDependencies.tokens().hashToken(token))
        .map(session -> session.attach(sessionDependencies));
  }
}
