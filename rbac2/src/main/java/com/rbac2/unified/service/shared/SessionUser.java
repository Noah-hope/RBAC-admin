package com.rbac2.unified.service.shared;

/**
 * 已认证的操作人，由会话拦截器解析令牌后交给 Service 做权限判断和日志记录。
 *
 * @param id 用户 ID
 * @param username 登录账号
 * @param name 姓名
 * @param departmentId 所属部门 ID
 * @param managementRole 管理身份：TOTAL_ADMIN、DEPARTMENT_ADMIN 或 NONE
 */
public record SessionUser(
    long id, String username, String name, Long departmentId, String managementRole) {

  /** 总管理员拥有全局管理范围。 */
  public boolean totalAdmin() {
    return "TOTAL_ADMIN".equals(managementRole);
  }

  /** 仅匹配部门管理员，不包含总管理员。 */
  public boolean departmentAdmin() {
    return "DEPARTMENT_ADMIN".equals(managementRole);
  }

  /** 判断当前用户是否具备管理身份。 */
  public boolean administrator() {
    return totalAdmin() || departmentAdmin();
  }

  /** 要求管理身份，具体数据范围由对应业务模块判断。 */
  public void requireAdministrator() {
    if (!administrator()) {
      throw new ManagementFailure(ManagementFailure.Reason.FORBIDDEN, "当前角色无权管理用户和部门。");
    }
  }

  /** 限制仅总管理员可执行的操作。 */
  public void requireTotalAdmin() {
    if (!totalAdmin()) {
      throw new ManagementFailure(ManagementFailure.Reason.FORBIDDEN, "当前操作仅限总管理员。");
    }
  }
}
