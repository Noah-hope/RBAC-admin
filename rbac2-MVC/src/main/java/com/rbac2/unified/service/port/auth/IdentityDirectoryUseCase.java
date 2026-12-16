package com.rbac2.unified.service.port.auth;

import com.rbac2.unified.service.port.auth.query.ListIdentityDepartmentUsersQuery;
import com.rbac2.unified.service.port.auth.query.ListIdentityDepartmentsQuery;
import com.rbac2.unified.service.port.auth.result.IdentityDepartmentResult;
import com.rbac2.unified.service.port.auth.result.IdentityDepartmentUserResult;
import com.rbac2.unified.service.port.auth.result.IdentityUserResult;
import com.rbac2.unified.service.port.common.PageResult;

/** 面向接入应用的组织与身份目录查询。 */
public interface IdentityDirectoryUseCase {

  /** 按上级部门逐级分页查询直接下级，并标记是否还有下级部门。 */
  PageResult<IdentityDepartmentResult> listIdentityDepartments(
      ListIdentityDepartmentsQuery query);

  /** 仅返回该部门直属用户，不包含下级部门的用户。 */
  PageResult<IdentityDepartmentUserResult> listIdentityDepartmentUsers(
      Long departmentId,
      ListIdentityDepartmentUsersQuery query);

  /** 按统一身份用户 ID 查询用户账号与姓名。 */
  IdentityUserResult lookupIdentityUser(Long userId);
}
