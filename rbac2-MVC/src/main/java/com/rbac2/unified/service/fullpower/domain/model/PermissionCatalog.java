package com.rbac2.unified.service.fullpower.domain.model;

import com.rbac2.unified.service.port.error.BusinessException;
import java.util.Collection;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;

/** 按应用状态和菜单关系校验权限集合。 */
public final class PermissionCatalog {
  private final Map<Long, Permission> permissions;
  private final Set<Long> activeApplications;

  /** 使用同一次读取的权限与启用应用。 */
  public PermissionCatalog(Collection<Permission> items, Set<Long> activeApplications) {
    permissions = items.stream().collect(Collectors.toUnmodifiableMap(Permission::getId, p -> p));
    this.activeApplications = Set.copyOf(activeApplications);
  }

  /** 按标识解析权限。 */
  public Permission require(Long id) {
    Permission value = permissions.get(id);
    if (value == null) {
      throw BusinessException.notFound("权限不存在");
    }
    return value;
  }

  /** 所有配置项都必须已登记。 */
  public void ensureAllExist(Collection<Long> ids) {
    ids.forEach(this::require);
  }

  /** 合并直接和继承权限后校验按钮归属。 */
  public void ensureMenusIncluded(Set<Long> ids) {
    for (Long id : ids) {
      Long menu = require(id).getParentId();
      if (menu != null && !ids.contains(menu)) {
        throw BusinessException.conflict("按钮权限缺少所属菜单");
      }
    }
  }

  /** 同时排除应用、权限本身和所属菜单停用的项。 */
  public Set<Long> filterActivePermissions(Set<Long> ids) {
    return ids.stream().filter(id -> {
      Permission p = require(id);
      Long menu = p.getParentId();
      return activeApplications.contains(p.getApplicationId()) && p.isActive()
          && (menu == null || ids.contains(menu) && require(menu).isActive());
    }).collect(Collectors.toUnmodifiableSet());
  }
}
