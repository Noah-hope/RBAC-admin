package com.rbac2.unified.service.fullpower.application.auth;

import com.rbac2.unified.service.fullpower.application.user.UserCatalogService;
import com.rbac2.unified.service.fullpower.domain.model.User;
import com.rbac2.unified.service.port.auth.SessionUseCase;
import com.rbac2.unified.service.port.auth.command.SignInCommand;
import com.rbac2.unified.service.port.auth.result.AuthenticatedSessionResult;
import com.rbac2.unified.service.port.auth.result.LoginResult;
import java.util.List;
import lombok.RequiredArgsConstructor;
import org.springframework.context.annotation.Primary;
import org.springframework.context.annotation.Profile;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** FullPower 登录、会话校验与注销的事务入口，只负责事务边界与领域对象转发。 */
@Service
@Primary
@Profile("fullpower")
@RequiredArgsConstructor
public class FullPowerSessionService implements SessionUseCase {
  private final UserCatalogService users;
  private final SessionCatalogService sessions;

  /** 在一个事务内由用户领域对象完成限流、密码校验、准入判定、摘要升级与会话签发。 */
  @Override
  @Transactional
  public LoginResult login(SignInCommand request, String address) {
    return sessions.toLoginResult(
        User.login(
            request.username(),
            request.password(),
            request.systems(),
            address,
            users.dependencies()));
  }

  /** 验签后由领域对象校验令牌主体和服务端会话。 */
  @Override
  @Transactional(readOnly = true)
  public AuthenticatedSessionResult authenticate(String token) {
    return sessions.toSessionResult(sessions.session().authenticate(token));
  }

  /** 撤销当前会话。 */
  @Override
  @Transactional
  public void logout(String token) {
    sessions.session().logout(token);
  }

  /** 按令牌受众确定目标应用。 */
  @Override
  public String applicationContext(List<String> audience, String applicationCode) {
    return sessions.audience(audience).application(applicationCode);
  }
}
