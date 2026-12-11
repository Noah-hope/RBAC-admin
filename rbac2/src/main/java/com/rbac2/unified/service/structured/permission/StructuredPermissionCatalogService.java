package com.rbac2.unified.service.structured.permission;

import com.rbac2.unified.infrastructure.persistence.PermissionSummaryMapper;
import com.rbac2.unified.infrastructure.persistence.entity.Permission;
import com.rbac2.unified.infrastructure.persistence.mapper.ApplicationMapper;
import com.rbac2.unified.infrastructure.persistence.mapper.PermissionMapper;
import com.rbac2.unified.service.port.permission.PermissionCatalogUseCase;
import com.rbac2.unified.service.port.permission.result.CatalogApplicationResult;
import com.rbac2.unified.service.port.permission.result.PermissionCatalogResult;
import com.rbac2.unified.service.shared.SessionUser;
import com.rbac2.unified.service.structured.department.StructuredDepartmentService;
import java.util.List;
import lombok.RequiredArgsConstructor;
import org.springframework.context.annotation.Profile;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * 权限目录查询：按应用分组列出全部权限，供角色编辑和授权页面选择。
 */
@Service
@Profile("structured")
@RequiredArgsConstructor
public class StructuredPermissionCatalogService implements PermissionCatalogUseCase {

  private final ApplicationMapper apps;

  private final PermissionMapper permissions;

  /**
   * 返回完整的权限目录。目录是完整结构，不分页。
   *
   * @param actor 当前操作人，必须是总管理员或部门管理员
   * @return 按应用 ID 排序的应用及其权限
   */
  @Transactional(readOnly = true)
  @Override
  public PermissionCatalogResult catalog(SessionUser actor) {
    StructuredDepartmentService.requireAdministrator(actor);
    List<Permission> all = permissions.findAll();
    return new PermissionCatalogResult(
        apps.findAll(Sort.by("id")).stream()
            .map(
                a ->
                    new CatalogApplicationResult(
                        a.getId(),
                        a.getName(),
                        a.getCode(),
                        all.stream()
                            .filter(p -> p.getApplicationId().equals(a.getId()))
                            .map(PermissionSummaryMapper::toResult)
                            .toList()))
            .toList());
  }
}
