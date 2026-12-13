package com.rbac2.unified.api.permission.vo;

import com.fasterxml.jackson.annotation.JsonInclude;
import com.rbac2.unified.api.department.vo.DepartmentRefVO;
import com.rbac2.unified.api.shared.vo.PageVO;
import com.rbac2.unified.api.shared.vo.RoleRefVO;
import java.util.List;

/** 按应用及直接、继承来源展示授权。 */
public record AuthorizationVO(List<AssignedRole> roles, List<Application> applications) {
  /** 已配置的角色及有效状态。 */
  public record AssignedRole(long id, String name, boolean directAssigned, boolean inherited,
                             boolean inheritanceEffective, boolean effective) {}

  /** 按应用分组的权限。 */
  public record Application(long applicationId, String applicationCode, String applicationName,
                            List<Grant> permissions) {}

  /** 单项权限和对应 API。 */
  public record Grant(long id, String name, String code, String type, Long parentId,
                      boolean effective, List<RoleRefVO> directSourceRoles,
                      List<RoleRefVO> inheritedSourceRoles, boolean accountDefault,
                      List<Endpoint> apis) {}

  /** 应用登记接口或固定的统一登录接口。 */
  @JsonInclude(JsonInclude.Include.NON_NULL)
  public record Endpoint(String kind, String operationId, String httpMethod, String path, Long apiId) {}

  /** 管理范围内的用户信息与授权。 */
  public record UserDetails(User user, AuthorizationVO authorization) {}

  /** 用户信息只包括授权页所需的资料。 */
  public record User(long id, String username, String name, DepartmentRefVO department, String status) {}

  /** 应用登录资格、可选 API 或选定接口的检查结果。 */
  @JsonInclude(JsonInclude.Include.NON_NULL)
  public record Access(String applicationCode, boolean loginAllowed, PageVO<ApiOption> apiOptions,
                       String operationId, Boolean apiAllowed) {}

  /** 接口下拉选项。 */
  public record ApiOption(String operationId, String httpMethod) {}
}
