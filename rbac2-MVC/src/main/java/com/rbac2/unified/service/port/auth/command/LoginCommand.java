package com.rbac2.unified.service.port.auth.command;

/** 边界校验 systems 恰有一个元素后取出目标应用编码。 */
public record LoginCommand(
        String username,
        String password,
        String applicationCode)
{
  /** 避免输出凭据。 */
  @Override
  public String toString() {
    return "LoginCommand[已隐藏]";
  }
}
