package com.rbac2.unified.service.port.auth;

import com.rbac2.unified.service.port.auth.command.LoginCommand;
import com.rbac2.unified.service.port.auth.result.AuthenticatedSessionResult;
import com.rbac2.unified.service.port.auth.result.LoginResult;

/** 登录与会话管理；每次登录仅面向单个目标应用，不同应用会话互不影响。 */
public interface SessionUseCase {

  /** 校验账密、账号状态、应用状态及登录权限后签发单应用令牌。 */
  LoginResult login(LoginCommand command);

  /** 校验令牌、会话与账号状态，供认证过滤器写入当前身份上下文。 */
  AuthenticatedSessionResult authenticate(String token);

  /** 只注销当前令牌对应的会话，不影响用户在其他应用的会话。 */
  void logout(String token);
}
