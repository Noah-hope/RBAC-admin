package com.rbac2.unified.service.fullpower.application.role;

import com.rbac2.unified.service.fullpower.domain.model.Api;
import com.rbac2.unified.service.fullpower.domain.model.BusinessApplication;
import com.rbac2.unified.service.fullpower.domain.model.Permission;
import com.rbac2.unified.service.fullpower.domain.model.PermissionCatalog;
import com.rbac2.unified.service.fullpower.domain.model.RoleHierarchy;
import com.rbac2.unified.service.fullpower.domain.model.RoleHierarchy.EffectivePermission;
import com.rbac2.unified.service.port.common.PermissionGrantResult;
import com.rbac2.unified.service.port.common.PermissionGrantResult.AssociatedApi;
import com.rbac2.unified.service.port.common.PermissionGrantResult.Source;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import lombok.AccessLevel;
import lombok.NoArgsConstructor;

/** 【GRASP 13.7 纯虚构】由映射器将已有的权限来源、应用名称和关联接口组装成授权明细，角色图无须了解返回格式。 */
@NoArgsConstructor(access = AccessLevel.PRIVATE)
public final class PermissionGrantResultMapper {

  /** 每项权限保留领域模型给出的全部来源路径。 */
  public static List<PermissionGrantResult> toResults(List<EffectivePermission> grants,
      RoleHierarchy hierarchy, PermissionCatalog permissions, Map<Long, BusinessApplication> apps,
      List<Api> endpoints) {
    Map<Long, List<AssociatedApi>> links = new HashMap<>();
    for (Api api : endpoints) {
      AssociatedApi link = new AssociatedApi(api.getOperationId(), api.getHttpMethod(), api.getPath());
      for (Long id : api.getPermissionIds()) {
        links.computeIfAbsent(id, key -> new ArrayList<>()).add(link);
      }
    }
    return grants.stream()
        .sorted(Comparator.comparing(EffectivePermission::permissionId))
        .map(item -> {
          Permission p = permissions.require(item.permissionId());
          List<Source> sources = item.rolePaths().stream()
              .map(path -> new Source(path.getLast(), hierarchy.require(path.getLast()).getName(), path)).toList();
          return new PermissionGrantResult(p.getId(), p.getApplicationId(), apps.get(p.getApplicationId()).getName(),
              p.getName(), p.getCode(), item.effective(), sources, links.getOrDefault(p.getId(), List.of()));
        }).toList();
  }
}
