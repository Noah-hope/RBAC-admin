package com.rbac2.unified.service.port.api;

import com.rbac2.unified.service.port.api.command.RegisterApiCommand;
import com.rbac2.unified.service.port.api.command.UpdateApiCommand;
import com.rbac2.unified.service.port.api.query.ListApisQuery;
import com.rbac2.unified.service.port.api.result.ApiResult;
import com.rbac2.unified.service.port.shared.result.PageResult;
import com.rbac2.unified.service.shared.ManagementFailure;
import com.rbac2.unified.service.shared.SessionUser;

/** ApiUseCase 的共用用例契约，由结构化和 DDD 实现分别提供。 */
public interface ApiUseCase {
  /**
   * 分页查询应用登记的 API。
   *
   * @param actor 当前操作人，必须是总管理员
   * @param query 查询条件和分页信息
   * @return 按 ID 排序的一页 API
   * @throws ManagementFailure 应用不存在时为 NOT_FOUND
   */
  PageResult<ApiResult> list(SessionUser actor, ListApisQuery query);

  /**
   * 为应用登记 API，并记录全局操作记录。
   *
   * @param actor 当前操作人，必须是总管理员
   * @param app 应用 ID
   * @param input 接口资料
   * @return 登记后的 API
   * @throws ManagementFailure 应用不存在时为 NOT_FOUND
   */
  ApiResult create(SessionUser actor, long app, RegisterApiCommand input);

  /**
   * 部分修改 API 资料，只覆盖请求中给出的字段。
   *
   * @param actor 当前操作人，必须是总管理员
   * @param app 应用 ID
   * @param id API ID
   * @param input 要修改的字段，至少一项
   * @return 修改后的 API
   * @throws ManagementFailure API 不存在为 NOT_FOUND，没有任何字段为 INVALID_REQUEST
   */
  ApiResult update(SessionUser actor, long app, long id, UpdateApiCommand input);

  /**
   * 移除 API 登记及其全部权限关联。
   *
   * @param actor 当前操作人，必须是总管理员
   * @param app 应用 ID
   * @param id API ID
   * @throws ManagementFailure API 不存在时为 NOT_FOUND
   */
  void delete(SessionUser actor, long app, long id);
}
