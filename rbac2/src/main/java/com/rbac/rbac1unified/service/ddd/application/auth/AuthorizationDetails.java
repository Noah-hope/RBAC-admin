package com.rbac.rbac1unified.service.ddd.application.auth;

import com.rbac.rbac1unified.service.ddd.application.role.RoleRefResult;
import com.rbac.rbac1unified.service.ddd.application.shared.PageResult;
import java.util.List;

/** 角色和权限的授权来源视图。 */
public record AuthorizationDetails(List<AssignedRole> roles, List<App> applications) {
  /** 角色的直接分配、继承和生效状态。 */
  public record AssignedRole(long id, String name, boolean direct, boolean inherited,
                             boolean inheritanceEffective, boolean effective) {}

  /** 按应用分组的授权。 */
  public record App(long id, String code, String name, List<Grant> permissions) {}

  /** 一项授权及直接和继承的来源。 */
  public record Grant(long id, String name, String code, String type, Long parentId, boolean effective,
      List<RoleRefResult> direct, List<RoleRefResult> inherited, boolean accountDefault, List<Endpoint> apis) {}

  /** 已关联的业务接口或统一登录接口。 */
  public record Endpoint(String kind, String operationId, String method, String path, Long id) {}

  /** 针对管理范围内账号的授权读模型。 */
  public record UserView(long id, String username, String name, long departmentId, String departmentName,
                         String status, AuthorizationDetails authorization) {}

  /** 对应用或指定接口的访问预览。 */
  public record Access(String code, boolean loginAllowed, PageResult<ApiOption> options,
                       String operationId, Boolean apiAllowed) {}

  /** 查询接口选项所需的标识和方法。 */
  public record ApiOption(String operationId, String method) {}
}
