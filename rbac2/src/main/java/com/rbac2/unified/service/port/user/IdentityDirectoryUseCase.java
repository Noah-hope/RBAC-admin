package com.rbac2.unified.service.port.user;

import com.rbac2.unified.service.port.shared.result.PageResult;
import com.rbac2.unified.service.port.user.query.ListIdentityDepartmentUsersQuery;
import com.rbac2.unified.service.port.user.query.ListIdentityDepartmentsQuery;
import com.rbac2.unified.service.port.user.result.IdentityDepartmentResult;
import com.rbac2.unified.service.port.user.result.IdentityDepartmentUserResult;
import com.rbac2.unified.service.port.user.result.IdentityUserResult;

/** IdentityDirectoryUseCase 的共用用例契约，由结构化和 DDD 实现分别提供。 */
public interface IdentityDirectoryUseCase {
  /** 分页查询根部门或指定部门的直接下级。 */
  PageResult<IdentityDepartmentResult> departments(long actorId, ListIdentityDepartmentsQuery query);

  /** 查找指定部门的启用用户，搜索范围仅限该部门。 */
  PageResult<IdentityDepartmentUserResult> departmentUsers(long actorId, ListIdentityDepartmentUsersQuery query);

  /** 按统一身份 ID 读取一个仍可用于选人的组织账号。 */
  IdentityUserResult user(long actorId, String application, long userId);
}
