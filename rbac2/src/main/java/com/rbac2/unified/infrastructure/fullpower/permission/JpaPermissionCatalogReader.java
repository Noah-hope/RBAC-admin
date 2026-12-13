package com.rbac2.unified.infrastructure.fullpower.permission;

import com.rbac2.unified.infrastructure.persistence.entity.Permission;
import com.rbac2.unified.infrastructure.persistence.mapper.ApplicationMapper;
import com.rbac2.unified.infrastructure.persistence.mapper.PermissionMapper;
import com.rbac2.unified.service.fullpower.domain.gateway.PermissionCatalogReader;
import com.rbac2.unified.service.fullpower.domain.model.PermissionCatalog;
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
  public List<PermissionCatalog.Application> read() {
    Sort byId = Sort.by("id");
    Map<Long, List<PermissionCatalog.Item>> entries = permissions.findAll(byId).stream()
        .collect(Collectors.groupingBy(Permission::getApplicationId,
            Collectors.mapping(row -> new PermissionCatalog.Item(row.getId(), row.getApplicationId(),
                row.getName(), row.getCode(), row.getType(), row.getParentId()), Collectors.toList())));
    return applications.findAll(byId).stream()
        .map(app -> new PermissionCatalog.Application(app.getId(), app.getName(), app.getCode(),
            entries.getOrDefault(app.getId(), List.of()))).toList();
  }
}
