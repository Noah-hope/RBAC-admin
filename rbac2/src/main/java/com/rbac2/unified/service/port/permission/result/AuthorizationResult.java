package com.rbac2.unified.service.port.permission.result;

import com.rbac2.unified.service.port.department.result.DepartmentRefResult;
import com.rbac2.unified.service.port.shared.result.RoleRefResult;
import java.util.List;

/** 按应用及直接、继承来源展示授权。 */
public record AuthorizationResult(List<AssignedRole> roles, List<Application> applications) {
  /** 已配置的角色及有效状态。 */
  public record AssignedRole(long id, String name, boolean directAssigned, boolean inherited,
                             boolean inheritanceEffective, boolean effective) {}

  /** 按应用分组的权限。 */
  public record Application(long applicationId, String applicationCode, String applicationName,
                            List<Grant> permissions) {}

  /** 单项权限和对应 API。 */
  public record Grant(long id, String name, String code, String type, Long parentId,
                      boolean effective, List<RoleRefResult> directSourceRoles,
                      List<RoleRefResult> inheritedSourceRoles, boolean accountDefault,
                      List<Endpoint> apis) {}

  /** 应用登记接口或固定的统一登录接口。 */

  public record Endpoint(String kind, String operationId, String httpMethod, String path, Long apiId) {
    public static Endpoint login() {
      return new Endpoint("UNIFIED_LOGIN", "login", "POST", "/auth/login", null);
    }
  }

  /** 管理范围内的用户信息与授权。 */
  public record UserDetails(User user, AuthorizationResult authorization) {}

  /** 用户信息只包括授权页所需的资料。 */
  public record User(long id, String username, String name, DepartmentRefResult department, String status) {}

}
