package com.rbac2.unified.service.port.user;

import com.rbac2.unified.service.port.shared.result.PageResult;
import com.rbac2.unified.service.port.user.query.ListIdentityDepartmentUsersQuery;
import com.rbac2.unified.service.port.user.query.ListIdentityDepartmentsQuery;
import com.rbac2.unified.service.port.user.result.IdentityDepartmentResult;
import com.rbac2.unified.service.port.user.result.IdentityDepartmentUserResult;
import com.rbac2.unified.service.port.user.result.IdentityUserResult;

/** 定义接入应用查询组织和用户身份的用例。 */
public interface IdentityDirectoryUseCase {
  /**
   * 分页查询根部门或指定部门的直接下级。
   *
   * @param actorId 调用者的用户 ID
   * @param query 目标应用、父部门和分页条件
   * @return 可用于选人的部门列表
   */
  PageResult<IdentityDepartmentResult> departments(long actorId, ListIdentityDepartmentsQuery query);

  /**
   * 分页查询指定部门中可用于选人的启用用户。
   *
   * @param actorId 调用者的用户 ID
   * @param query 目标应用、部门和分页条件
   * @return 当前部门的用户列表
   */
  PageResult<IdentityDepartmentUserResult> departmentUsers(long actorId, ListIdentityDepartmentUsersQuery query);

  /**
   * 按统一身份 ID 读取可用于选人的组织账号。
   *
   * @param actorId 调用者的用户 ID
   * @param application 目标应用编码
   * @param userId 要查询的用户 ID
   * @return 接入应用可读取的用户身份信息
   */
  IdentityUserResult user(long actorId, String application, long userId);
}
