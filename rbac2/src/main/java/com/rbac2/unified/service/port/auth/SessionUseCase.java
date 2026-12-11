package com.rbac2.unified.service.port.auth;

import com.rbac2.unified.service.port.auth.command.SignInCommand;
import com.rbac2.unified.service.port.auth.result.LoginResult;
import com.rbac2.unified.service.shared.AuthenticationFailure;
import com.rbac2.unified.service.shared.ManagementFailure;
import com.rbac2.unified.service.shared.SessionUser;
import java.util.List;

/** SessionUseCase 的共用用例契约，由结构化和 DDD 实现分别提供。 */
public interface SessionUseCase {
  /**
   * 登录并签发访问令牌。
   *
   * <p>先校验账号密码再检查账号状态，避免向未通过密码校验的请求暴露账号是否停用；
   * 只有密码错误计入失败次数。
   *
   * @param request 登录请求，systems 是令牌可用于的应用编码
   * @param address 客户端来源地址，用于限制失败次数
   * @return 访问令牌及有效期
   * @throws AuthenticationFailure 账号密码错误、账号停用或尝试过于频繁
   * @throws ManagementFailure 选择的应用重复或未登记时为 INVALID_REQUEST
   */
  LoginResult login(SignInCommand request, String address);

  /**
   * 校验令牌签名、服务端会话和账号状态，得到当前操作人。
   *
   * @param token Bearer 令牌
   * @return 操作人和令牌适用的应用编码
   * @throws AuthenticationFailure 令牌无效、会话已失效或账号停用时为 UNAUTHENTICATED
   */
  AuthenticatedSession authenticate(String token);

  /**
   * 退出登录，删除该令牌对应的服务端会话。
   *
   * @param token Bearer 令牌
   * @throws AuthenticationFailure 会话不存在（已退出或已失效）时为 UNAUTHENTICATED
   */
  void logout(String token);

  /**
   * 确定本次请求的目标应用。
   *
   * <p>未指定应用时，令牌必须只适用于一个应用；指定的应用必须在令牌的适用范围内。
   *
   * @param audience 令牌适用的应用编码
   * @param applicationCode 请求指定的应用编码，可为 {@code null}
   * @return 目标应用编码
   * @throws ManagementFailure 无法确定应用时为 INVALID_REQUEST，令牌不适用时为 APPLICATION_MISMATCH
   */
  String applicationContext(List<String> audience, String applicationCode);

  /** 会话认证结果，包含当前操作人及令牌受众。 */
  record AuthenticatedSession(SessionUser actor, List<String> audience) {}
}
