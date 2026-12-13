package com.rbac2.unified.service.port.auth.gateway;

/** 各登录实现共用的来源地址限流端口。 */
public interface LoginAttemptGuard {
  /** 达到失败次数上限时拒绝继续登录。 */
  void requireAvailable(String address);

  /** 只记录账号或密码校验失败。 */
  void recordFailure(String address);

  /** 成功登录后清除该地址的失败计数。 */
  void recordSuccess(String address);
}
