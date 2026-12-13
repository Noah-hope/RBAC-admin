package com.rbac2.unified.service.port.user.result;

import com.rbac2.unified.service.port.department.result.DepartmentRefResult;
import com.rbac2.unified.service.port.shared.result.RoleRefResult;
import java.util.List;

/**
 * 用户的用例结果。
 *
 * @param id 用户 ID
 * @param username 登录账号
 * @param name 姓名
 * @param department 所属部门
 * @param status 账号状态
 * @param departmentAdministrator 是否为部门管理员
 * @param businessRoles 直接分配的业务角色
 */
public record UserResult(
    long id,
    String username,
    String name,
    DepartmentRefResult department,
    String status,
    boolean departmentAdministrator,
    List<RoleRefResult> businessRoles,
    String phone) {
  /** 兼容不返回手机号的实现。 */
  public UserResult(long id, String username, String name, DepartmentRefResult department, String status,
                boolean departmentAdministrator, List<RoleRefResult> businessRoles) {
    this(id, username, name, department, status, departmentAdministrator, businessRoles, null);
  }
}
