package com.rbac.rbac1unified.service;

import com.rbac.rbac1unified.dto.ApiDTO;
import com.rbac.rbac1unified.dto.ApiUpdateDTO;
import com.rbac.rbac1unified.vo.ApiVO;
import com.rbac.rbac1unified.vo.PageVO;

/** ApiService 的共用用例契约，由结构化和 DDD 实现分别提供。 */
public interface ApiService {
  /**
   * 分页查询应用登记的 API。
   *
   * @param actor 当前操作人，必须是总管理员
   * @param app 应用 ID
   * @param keyword 匹配 operationId 或路径，空串表示不过滤
   * @param page 页码，从 1 开始
   * @param pageSize 每页条数
   * @return 按 ID 排序的一页 API
   * @throws ManagementFailure 应用不存在时为 NOT_FOUND
   */
  PageVO<ApiVO> list(SessionUser actor, long app, String keyword, int page, int pageSize);

  /**
   * 为应用登记 API，并记录全局操作记录。
   *
   * @param actor 当前操作人，必须是总管理员
   * @param app 应用 ID
   * @param input 接口资料
   * @return 登记后的 API
   * @throws ManagementFailure 应用不存在时为 NOT_FOUND
   */
  ApiVO create(SessionUser actor, long app, ApiDTO input);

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
  ApiVO update(SessionUser actor, long app, long id, ApiUpdateDTO input);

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
