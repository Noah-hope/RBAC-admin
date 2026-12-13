package com.rbac2.unified.service.ddd.application.permission;

import com.rbac2.unified.service.ddd.domain.model.BusinessApplication;
import com.rbac2.unified.service.ddd.domain.model.Permission;
import com.rbac2.unified.service.ddd.domain.model.PermissionCatalog;
import com.rbac2.unified.service.ddd.domain.repository.BusinessApplicationRepository;
import com.rbac2.unified.service.ddd.domain.repository.PermissionRepository;
import com.rbac2.unified.service.port.permission.PermissionCatalogUseCase;
import com.rbac2.unified.service.port.permission.result.CatalogApplicationResult;
import com.rbac2.unified.service.port.permission.result.PermissionCatalogResult;
import com.rbac2.unified.service.port.permission.result.PermissionSummaryResult;
import com.rbac2.unified.service.shared.SessionUser;
import lombok.RequiredArgsConstructor;
import org.springframework.context.annotation.Profile;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * 查询服务：角色配置权限目录，总管理员和部门管理员只读访问。
 *
 * <p>返回原始登记的菜单和按钮，不代表某个角色的有效授权；读取目录也不意味着可以配置角色。
 */
@Service
@Profile("ddd")
@RequiredArgsConstructor
public class DddPermissionCatalogService implements PermissionCatalogUseCase {

  private final BusinessApplicationRepository applications;
  private final PermissionRepository permissions;

  /** 按应用列出全部登记的菜单和按钮。 */
  @Override
  @Transactional(readOnly = true)
  public PermissionCatalogResult catalog(SessionUser actor) {
    actor.requireAdministrator();
    PermissionCatalog catalog = permissions.loadCatalog();
    return new PermissionCatalogResult(
        applications.findAll().stream().map(application -> entry(application, catalog)).toList());
  }

  /** 组装一个应用及其登记的权限。 */
  private static CatalogApplicationResult entry(
      BusinessApplication application, PermissionCatalog catalog) {
    return new CatalogApplicationResult(
        application.getId(),
        application.getName(),
        application.getCode(),
        catalog.permissionsIn(application.getId()).stream()
            .map(DddPermissionCatalogService::item)
            .toList());
  }

  /** 权限 → 权限摘要。 */
  private static PermissionSummaryResult item(Permission permission) {
    return new PermissionSummaryResult(
        permission.id(),
        permission.applicationId(),
        permission.name(),
        permission.code(),
        permission.type().name(),
        permission.parentId());
  }
}
