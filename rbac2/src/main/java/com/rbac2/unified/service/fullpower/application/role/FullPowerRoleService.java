package com.rbac2.unified.service.fullpower.application.role;

import com.rbac2.unified.service.fullpower.domain.model.Role;
import com.rbac2.unified.service.fullpower.domain.model.RoleConfiguration;
import com.rbac2.unified.service.fullpower.domain.model.RoleHierarchy;
import com.rbac2.unified.service.port.role.RoleUseCase;
import com.rbac2.unified.service.port.role.command.ConfigureRoleCommand;
import com.rbac2.unified.service.port.role.query.ListRolesQuery;
import com.rbac2.unified.service.port.role.result.RoleDetailsResult;
import com.rbac2.unified.service.port.role.result.RoleSummaryResult;
import com.rbac2.unified.service.port.shared.result.PageResult;
import com.rbac2.unified.service.shared.SessionUser;
import lombok.RequiredArgsConstructor;
import org.springframework.context.annotation.Primary;
import org.springframework.context.annotation.Profile;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** 角色查询、继承配置和删除的独立用例入口。 */
@Service
@Primary
@Profile("fullpower")
@RequiredArgsConstructor
public class FullPowerRoleService implements RoleUseCase {
  private final RoleCatalogService catalog;

  /** 总管理员查看全部角色，部门管理员仅查看业务角色。 */
  @Override
  @Transactional(readOnly = true)
  public PageResult<RoleSummaryResult> list(SessionUser actor, ListRolesQuery query) {
    return catalog.list(query, RoleHierarchy.visibleType(actor, query.roleType()));
  }

  /** 查询角色和其授权来源。 */
  @Override
  @Transactional(readOnly = true)
  public RoleDetailsResult get(SessionUser actor, long id) {
    return catalog.toResult(catalog.hierarchy().get(actor, id, catalog.dependencies().roles()));
  }

  /** 新增角色、校验并记录成功审计。 */
  @Override
  @Transactional
  public RoleDetailsResult create(SessionUser actor, ConfigureRoleCommand input) {
    return catalog.toResult(catalog.draft(new RoleConfiguration(input.getName(), input.getDescription(),
        input.getPermissionIds(), input.getInheritedRoleIds())).register(actor));
  }

  /** 更新角色后只为实际发生的变化记录审计。 */
  @Override
  @Transactional
  public RoleDetailsResult update(SessionUser actor, long id, ConfigureRoleCommand input) {
    Role.requireManagement(actor);
    RoleHierarchy graph = catalog.lockHierarchy();
    return catalog.toResult(catalog.load(graph, id).update(actor, new RoleConfiguration(input.getName(),
        input.getDescription(), input.getPermissionIds(), input.getInheritedRoleIds()), graph));
  }

  /** 在权限中心锁保护下检查引用后删除角色。 */
  @Override
  @Transactional
  public void delete(SessionUser actor, long id) {
    Role.requireManagement(actor);
    RoleHierarchy graph = catalog.lockHierarchy();
    catalog.load(graph, id).remove(actor, graph);
  }
}
