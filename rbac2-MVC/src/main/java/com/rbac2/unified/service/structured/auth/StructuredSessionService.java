package com.rbac2.unified.service.structured.auth;

import com.rbac2.unified.infrastructure.persistence.entity.ApplicationEntity;
import com.rbac2.unified.infrastructure.persistence.entity.SessionEntity;
import com.rbac2.unified.infrastructure.persistence.entity.UserEntity;
import com.rbac2.unified.infrastructure.persistence.repository.ApplicationJpaRepository;
import com.rbac2.unified.infrastructure.persistence.repository.SessionJpaRepository;
import com.rbac2.unified.infrastructure.persistence.repository.UserJpaRepository;
import com.rbac2.unified.infrastructure.security.ProtectedData;
import com.rbac2.unified.service.port.auth.SessionUseCase;
import com.rbac2.unified.service.port.auth.TokenService;
import com.rbac2.unified.service.port.auth.command.LoginCommand;
import com.rbac2.unified.service.port.auth.result.AuthenticatedSessionResult;
import com.rbac2.unified.service.port.auth.result.LoginResult;
import com.rbac2.unified.service.port.common.PasswordHasher;
import com.rbac2.unified.service.port.common.ResourceStatus;
import com.rbac2.unified.service.port.error.BusinessException;
import com.rbac2.unified.service.structured.role.StructuredGrants;
import java.time.Instant;
import lombok.RequiredArgsConstructor;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** 校验登录资格并管理单应用会话。 */
@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
@ConditionalOnProperty(name = "app.backend-strategy", havingValue = "structured", matchIfMissing = true)
public class StructuredSessionService implements SessionUseCase {
  private final SessionJpaRepository sessions;
  private final UserJpaRepository users;
  private final ApplicationJpaRepository applications;
  private final PasswordHasher passwords;
  private final ProtectedData protection;
  private final TokenService tokens;
  private final StructuredGrants grants;

  @Value("${app.session.ttl-seconds:3600}")
  private long ttlSeconds;

  /** 校验账号密码和目标应用的登录按钮权限后创建独立会话。 */
  @Override
  @Transactional
  public LoginResult login(LoginCommand command) {
    UserEntity user = users.findByUsername(command.username())
        .orElseThrow(() -> BusinessException.unauthenticated("账号或密码错误"));
    protection.verify(user.getProfileMac(), protection.profile(user));
    if (!passwords.matches(command.password(), user.getPasswordHash())) {
      throw BusinessException.unauthenticated("账号或密码错误");
    }
    ApplicationEntity app = applications.findByCode(command.applicationCode())
        .orElseThrow(() -> BusinessException.forbidden("应用不可用"));
    if (!grants.hasPermission(user, app.getId(), "application:login")) {
      throw BusinessException.forbidden("不允许登录该应用");
    }
    Instant expiresAt = Instant.ofEpochSecond(Instant.now().getEpochSecond() + ttlSeconds);
    TokenService.IssuedToken token = tokens.issueToken(user.getId(), app.getCode(), expiresAt);
    SessionEntity session = new SessionEntity();
    session.setUserId(user.getId());
    session.setApplicationId(app.getId());
    session.setTokenHash(token.tokenHash());
    session.setExpiresAt(expiresAt);
    sessions.save(session);
    return new LoginResult(token.rawToken(), "Bearer", ttlSeconds);
  }

  @Override
  public AuthenticatedSessionResult authenticate(String token) {
    tokens.verifyToken(token);
    SessionEntity session = sessions.findById(tokens.hashToken(token))
        .filter(item -> item.getExpiresAt().isAfter(Instant.now()))
        .orElseThrow(() -> BusinessException.unauthenticated("会话已失效"));
    UserEntity user = users.findById(session.getUserId())
        .orElseThrow(() -> BusinessException.unauthenticated("用户不存在"));
    protection.verify(user.getProfileMac(), protection.profile(user));
    ApplicationEntity app = applications.findById(session.getApplicationId())
        .filter(item -> item.getStatus() == ResourceStatus.ACTIVE)
        .orElseThrow(() -> BusinessException.unauthenticated("应用不可用"));
    if (user.getStatus() != ResourceStatus.ACTIVE) {
      throw BusinessException.unauthenticated("账号不可用");
    }
    return new AuthenticatedSessionResult(user.getId(), app.getCode());
  }

  @Override
  @Transactional
  public void logout(String token) {
    sessions.deleteById(tokens.hashToken(token));
  }
}
