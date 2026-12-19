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

  /** 保留所有权限配置，只有启用应用的权限可能生效。 */
  public static PermissionCatalog forApplications(Collection<Permission> items,
      Collection<BusinessApplication> applications) {
    Set<Long> active = applications.stream().filter(BusinessApplication::isActive)
        .map(BusinessApplication::getId).collect(Collectors.toSet());
    return new PermissionCatalog(items, active);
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

  /** 只计算本目录覆盖的权限，单项鉴权的目录可以只装入目标权限及其菜单。 */
  public Set<Long> filterActivePermissions(Set<Long> ids) {
    return ids.stream().filter(permissions::containsKey).filter(id -> {
      Permission p = require(id);
      return activeApplications.contains(p.getApplicationId()) && p.isActive() && menuAvailable(p, ids);
    }).collect(Collectors.toUnmodifiableSet());
  }

  private boolean menuAvailable(Permission permission, Set<Long> ids) {
    if (permission.getParentId() == null) {
      return true;
    }
    Permission menu = permissions.get(permission.getParentId());
    return menu != null && menu.belongsTo(permission.getApplicationId()) && menu.isActive()
        && ids.contains(menu.getId());
  }
}
