package com.rbac2.unified.service.port.role;

import com.rbac2.unified.service.port.common.PageResult;
import com.rbac2.unified.service.port.common.ResourceStatus;
import com.rbac2.unified.service.port.role.command.ConfigureRoleCommand;
import com.rbac2.unified.service.port.role.query.ListRolesQuery;
import com.rbac2.unified.service.port.role.result.RoleAuthorizationResult;
import com.rbac2.unified.service.port.role.result.RoleResult;

/** 角色名称全局唯一，停用期间保留名称。角色不绑定应用，不以角色名或类型判权。 */
public interface RoleUseCase {

  /** 按关键字和状态分页查询角色。 */
  PageResult<RoleResult> listRoles(ListRolesQuery query);

  /** 校验继承无环、按钮所属菜单（含继承）及授权约束，保存后立即生效。 */
  RoleResult createRole(ConfigureRoleCommand command);

  /** 查询角色基本信息、直接父角色及直接权限。 */
  RoleResult getRole(Long roleId);

  /** 按最终完整配置校验继承无环、按钮所属菜单及受影响的授权约束。 */
  RoleResult updateRole(Long roleId, ConfigureRoleCommand command);

  /** 删除前须满足：无用户持有、无父子继承关系、且未被约束规则引用。 */
  void deleteRole(Long roleId);

  /** 停用角色不提供任何权限；状态变更须满足受影响的授权约束。 */
  RoleResult changeRoleStatus(Long roleId, ResourceStatus status);

  /** 查询角色直接与继承的有效权限及来源路径；applicationId 为空时返回全部应用。 */
  RoleAuthorizationResult getRoleAuthorization(Long roleId, Long applicationId);
}
