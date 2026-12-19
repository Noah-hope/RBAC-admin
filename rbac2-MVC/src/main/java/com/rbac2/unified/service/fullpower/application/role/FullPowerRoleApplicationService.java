package com.rbac2.unified.service.fullpower.application.role;

import com.rbac2.unified.service.fullpower.domain.model.Role;
import com.rbac2.unified.service.port.common.PageResult;
import com.rbac2.unified.service.port.common.ResourceStatus;
import com.rbac2.unified.service.port.role.RoleUseCase;
import com.rbac2.unified.service.port.role.command.ConfigureRoleCommand;
import com.rbac2.unified.service.port.role.query.ListRolesQuery;
import com.rbac2.unified.service.port.role.result.RoleAuthorizationResult;
import com.rbac2.unified.service.port.role.result.RoleResult;
import java.util.Set;
import lombok.RequiredArgsConstructor;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** 角色用例的事务入口，继承配置与约束检查由角色完成。 */
@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
@ConditionalOnProperty(name = "app.backend-strategy", havingValue = "fullpower")
public class FullPowerRoleApplicationService implements RoleUseCase {

  private final RoleCatalogService catalog;

  /** 按名称、描述和状态查询角色。 */
  @Override
  public PageResult<RoleResult> listRoles(ListRolesQuery filter) {
    return catalog.listRoles(filter);
  }

  /** 查询角色及直接配置。 */
  @Override
  public RoleResult getRole(Long id) {
    return catalog.getRole(id);
  }

  /** 新增角色并配置父角色与直接权限。 */
  @Override
  @Transactional
  public RoleResult createRole(ConfigureRoleCommand command) {
    return catalog.toResult(catalog.createRole(command));
  }

  /** 整体修改角色资料、继承关系和直接权限。 */
  @Override
  @Transactional
  public RoleResult updateRole(Long id, ConfigureRoleCommand command) {
    Role role = catalog.load(id);
    return catalog.toResult(role.update(command.name(), command.description(),
        Set.copyOf(command.parentRoleIds()), Set.copyOf(command.permissionIds())));
  }

  /** 启停角色后检查两类授权关系。 */
  @Override
  @Transactional
  public RoleResult changeRoleStatus(Long id, ResourceStatus status) {
    return catalog.toResult(catalog.load(id).changeStatus(status));
  }

  /** 查询角色的权限与全部来源。 */
  @Override
  public RoleAuthorizationResult getRoleAuthorization(Long id, Long applicationId) {
    return catalog.getRoleAuthorization(id, applicationId);
  }

  /** 检查用户、上下级角色及约束引用后删除。 */
  @Override
  @Transactional
  public void deleteRole(Long id) {
    catalog.load(id).delete();
  }
}
