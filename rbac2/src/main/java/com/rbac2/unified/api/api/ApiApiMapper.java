package com.rbac2.unified.api.api;

import com.rbac2.unified.api.api.dto.ApiDTO;
import com.rbac2.unified.api.api.dto.ApiUpdateDTO;
import com.rbac2.unified.api.api.vo.ApiVO;
import com.rbac2.unified.service.port.api.command.RegisterApiCommand;
import com.rbac2.unified.service.port.api.command.UpdateApiCommand;
import com.rbac2.unified.service.port.api.result.ApiResult;

/** 在 HTTP 接口模型与共用业务契约之间转换。 */
public final class ApiApiMapper {

  private ApiApiMapper() {}

  /** 将已校验的请求转换为RegisterApi用例命令。 */
  public static RegisterApiCommand toCommand(ApiDTO request) {
    return new RegisterApiCommand(
        request.getOperationId(),
        request.getHttpMethod(),
        request.getPath());
  }

  /** 将已校验的请求转换为UpdateApi用例命令。 */
  public static UpdateApiCommand toCommand(ApiUpdateDTO request) {
    return new UpdateApiCommand(
        request.getOperationId(),
        request.getHttpMethod(),
        request.getPath());
  }

  /** 将Api用例结果转换为 HTTP 响应。 */
  public static ApiVO toVO(ApiResult result) {
    if (result == null) {
      return null;
    }
    return new ApiVO(
        result.id(),
        result.applicationId(),
        result.operationId(),
        result.httpMethod(),
        result.path(),
        result.permissionIds());
  }

}
