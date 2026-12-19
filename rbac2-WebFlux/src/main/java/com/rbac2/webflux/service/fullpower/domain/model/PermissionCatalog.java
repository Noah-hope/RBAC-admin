package com.rbac2.webflux.service.fullpower.domain.model;

import java.util.Collection;
import java.util.Map;
import java.util.Set;
import java.util.function.Function;
import java.util.stream.Collectors;
import lombok.Getter;

/** 单应用权限目录，根据一条直接角色的完整继承范围校验菜单依赖。 */
public final class PermissionCatalog {
  @Getter
  private final BusinessApplication application;
  private final Map<Long, Permission> permissions;

  /** 按 ID 索引，保留停用配置供判断。 */
  public PermissionCatalog(BusinessApplication application, Collection<Permission> permissions) {
    this.application = application;
    this.permissions = permissions.stream()
        .collect(Collectors.toUnmodifiableMap(Permission::id, Function.identity()));
  }

  /** 返回已生效权限的标识。 */
  public String codeOf(Long id) {
    return permissions.get(id).code();
  }

  /** 只保留启用且满足菜单条件的权限。 */
  public Set<Long> filterActivePermissions(Set<Long> ids) {
    return ids.stream()
        .filter(this::isActive)
        .filter(id -> satisfiesMenuRequirement(id, ids))
        .collect(Collectors.toUnmodifiableSet());
  }

  /** 有所属菜单时，同一直接角色的继承范围内必须包含该启用菜单。 */
  private boolean satisfiesMenuRequirement(Long permissionId, Set<Long> permissionIds) {
    Long menuId = permissions.get(permissionId).parentId();
    return menuId == null || (permissionIds.contains(menuId) && isActive(menuId));
  }

  private boolean isActive(Long id) {
    Permission permission = permissions.get(id);
    return permission != null && permission.activeIn(application);
  }
}
