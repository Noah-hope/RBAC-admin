package com.rbac2.unified.infrastructure.fullpower.permission;

import com.rbac2.unified.infrastructure.persistence.PermissionSummaryMapper;
import com.rbac2.unified.infrastructure.persistence.entity.Permission;
import com.rbac2.unified.infrastructure.persistence.mapper.ApplicationMapper;
import com.rbac2.unified.infrastructure.persistence.mapper.PermissionMapper;
import com.rbac2.unified.service.fullpower.application.permission.PermissionCatalogReader;
import com.rbac2.unified.service.port.permission.result.CatalogApplicationResult;
import com.rbac2.unified.service.port.permission.result.PermissionCatalogResult;
import com.rbac2.unified.service.port.permission.result.PermissionSummaryResult;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;
import lombok.RequiredArgsConstructor;
import org.springframework.context.annotation.Profile;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Repository;

/** 复用应用和权限表批量读取完整权限目录。 */
@Repository
@Profile("fullpower")
@RequiredArgsConstructor
public class JpaPermissionCatalogReader implements PermissionCatalogReader {
  private final ApplicationMapper applications;
  private final PermissionMapper permissions;

  /** 列出各应用登记的权限，包括登录权限。 */
  @Override
  public PermissionCatalogResult read() {
    Sort byId = Sort.by("id");
    Map<Long, List<PermissionSummaryResult>> entries = permissions.findAll(byId).stream()
        .collect(Collectors.groupingBy(Permission::getApplicationId,
            Collectors.mapping(PermissionSummaryMapper::toResult, Collectors.toList())));
    return new PermissionCatalogResult(applications.findAll(byId).stream()
        .map(app -> new CatalogApplicationResult(app.getId(), app.getName(), app.getCode(),
            entries.getOrDefault(app.getId(), List.of()))).toList());
  }
}
