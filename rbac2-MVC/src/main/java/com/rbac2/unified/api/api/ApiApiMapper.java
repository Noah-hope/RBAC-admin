package com.rbac2.unified.api.api;

import com.rbac2.unified.api.api.dto.ConfigureApiDTO;
import com.rbac2.unified.api.api.vo.ApiVO;
import com.rbac2.unified.service.port.api.command.ConfigureApiCommand;
import com.rbac2.unified.service.port.api.query.ListApisQuery;
import com.rbac2.unified.service.port.api.result.ApiResult;
import com.rbac2.unified.service.port.common.RequestMethod;
import lombok.AccessLevel;
import lombok.NoArgsConstructor;

/** 接口模块的请求与响应映射。 */
@NoArgsConstructor(access = AccessLevel.PRIVATE)
public final class ApiApiMapper {

  /** 组装查询条件。 */
  public static ListApisQuery toListApisQuery(
      String keyword, Long permissionId, RequestMethod httpMethod, long page, int pageSize) {
    return new ListApisQuery(keyword, permissionId, httpMethod, page, pageSize);
  }

  /** 将请求转换为接口配置命令。 */
  public static ConfigureApiCommand toCommand(ConfigureApiDTO input) {
    return new ConfigureApiCommand(
        input.operationId(), input.httpMethod(), input.path(), input.permissionIds());
  }

  /** 将用例结果转换为响应。 */
  public static ApiVO toVO(ApiResult result) {
    return new ApiVO(
        result.id(),
        result.applicationId(),
        result.operationId(),
        result.httpMethod(),
        result.path(),
        result.permissionIds());
  }
}
