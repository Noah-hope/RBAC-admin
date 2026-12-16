package com.rbac2.unified.service.port.api;

import com.rbac2.unified.service.port.api.command.ConfigureApiCommand;
import com.rbac2.unified.service.port.api.query.ListApisQuery;
import com.rbac2.unified.service.port.api.result.ApiResult;
import com.rbac2.unified.service.port.common.PageResult;

/** 应用内 API 登记与权限关联管理；同应用内 operationId 与「方法+路径」均唯一。 */
public interface ApiUseCase {

  /** 按关键字、关联权限和请求方法分页查询接口。 */
  PageResult<ApiResult> listApis(Long applicationId, ListApisQuery query);

  /** 校验应用内双重唯一约束及关联权限同属该应用。 */
  ApiResult createApi(Long applicationId, ConfigureApiCommand command);

  /** 查询单个接口及关联的权限 ID 列表。 */
  ApiResult getApi(Long applicationId, Long apiId);

  /** 校验双重唯一约束，permissionIds 为全量替换（空列表清空关联）。 */
  ApiResult updateApi(Long applicationId, Long apiId, ConfigureApiCommand command);

  /** 删除前须先解除与所有权限的关联，否则拒绝删除。 */
  void deleteApi(Long applicationId, Long apiId);
}
