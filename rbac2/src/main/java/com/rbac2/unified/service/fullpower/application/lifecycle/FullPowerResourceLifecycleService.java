package com.rbac2.unified.service.fullpower.application.lifecycle;

import com.rbac2.unified.service.fullpower.application.role.RoleCatalogService;
import com.rbac2.unified.service.fullpower.domain.model.Role;
import com.rbac2.unified.service.fullpower.domain.model.RoleHierarchy;
import com.rbac2.unified.service.port.lifecycle.ResourceLifecycleUseCase;
import com.rbac2.unified.service.port.role.result.RoleDetailsResult;
import com.rbac2.unified.service.shared.SessionUser;
import lombok.RequiredArgsConstructor;
import org.springframework.context.annotation.Primary;
import org.springframework.context.annotation.Profile;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** 资源删除、角色启停和成功审计的事务入口。 */
@Service
@Primary
@Profile("fullpower")
@RequiredArgsConstructor
public class FullPowerResourceLifecycleService implements ResourceLifecycleUseCase {
  private final LifecycleCatalogService catalog;
  private final RoleCatalogService roles;

  /** 退出组织并记录事件发生时的部门。 */
  @Override
  @Transactional
  public void deleteUser(SessionUser actor, long id) {
    catalog.removal().removeUser(actor, id);
  }

  /** 删除无人引用的应用和目录。 */
  @Override
  @Transactional
  public void deleteApplication(SessionUser actor, long id) {
    catalog.removal().removeApplication(actor, id);
  }

  /** 删除无人引用的权限。 */
  @Override
  @Transactional
  public void deletePermission(SessionUser actor, long appId, long id) {
    catalog.removal().removePermission(actor, appId, id);
  }

  /** 状态变更影响有效角色及权限，校验失败时回滚。 */
  @Override
  @Transactional
  public RoleDetailsResult changeRoleStatus(SessionUser actor, long id, String status) {
    Role.requireManagement(actor);
    RoleHierarchy graph = roles.lockHierarchy();
    return roles.toResult(roles.load(graph, id).changeStatus(actor, status, graph));
  }
}
