package com.rbac2.unified.api.auth;

import com.rbac2.unified.api.auth.dto.LoginDTO;
import com.rbac2.unified.api.auth.vo.CurrentUserVO;
import com.rbac2.unified.api.auth.vo.LoginVO;
import com.rbac2.unified.service.port.auth.command.SignInCommand;
import com.rbac2.unified.service.port.auth.result.CurrentUserResult;
import com.rbac2.unified.service.port.auth.result.LoginResult;

/** 在 HTTP 接口模型与共用业务契约之间转换。 */
public final class AuthApiMapper {

  private AuthApiMapper() {}

  /** 将已校验的请求转换为SignIn用例命令。 */
  public static SignInCommand toCommand(LoginDTO request) {
    return new SignInCommand(
        request.username(),
        request.password(),
        request.systems());
  }

  /** 将CurrentUser用例结果转换为 HTTP 响应。 */
  public static CurrentUserVO toVO(CurrentUserResult result) {
    if (result == null) {
      return null;
    }
    return new CurrentUserVO(
        result.subject(),
        result.roles(),
        result.permissions(),
        result.name(),
        result.no(),
        result.id(),
        result.departmentId(),
        result.managementRole());
  }

  /** 将Login用例结果转换为 HTTP 响应。 */
  public static LoginVO toVO(LoginResult result) {
    if (result == null) {
      return null;
    }
    return new LoginVO(
        result.accessToken(),
        result.tokenType(),
        result.expiresIn());
  }

}
