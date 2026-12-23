package com.rbac2.webflux.service.fullpower.domain.model;

import java.util.ArrayDeque;
import java.util.Collection;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Function;
import java.util.stream.Collectors;

/** 【GRASP 13.5 高内聚】角色名称和有效权限的计算都在同一张继承图上沿启用路径展开，计算时无须外部查询。 */
public final class RoleHierarchy {
  private final Map<Long, Role> roles;

  /** 索引包含停用角色的完整层级。 */
  public RoleHierarchy(Collection<Role> roles) {
    this.roles = roles.stream()
        .collect(Collectors.toUnmodifiableMap(Role::id, Function.identity()));
  }

  /** 每个有效角色只展开一次，多父继承的其他有效路径仍可到达同一祖先。 */
  public Set<Long> effectiveRoles(Set<Long> directRoleIds) {
    Set<Long> active = new HashSet<>();
    ArrayDeque<Long> pending = new ArrayDeque<>(directRoleIds);
    while (!pending.isEmpty()) {
      Role role = roles.get(pending.removeFirst());
      if (role.isActive() && active.add(role.id())) {
        pending.addAll(role.parentIds());
      }
    }
    return Set.copyOf(active);
  }

  /** 按角色 ID 排序，与权限管理工程的身份查询保持一致。 */
  public List<String> roleNames(Set<Long> directRoleIds) {
    return effectiveRoles(directRoleIds).stream()
        .sorted()
        .map(roles::get)
        .map(Role::name)
        .distinct()
        .toList();
  }

  /** 逐个直接角色满足菜单依赖后再合并，避免跨直接角色拼接菜单和按钮。 */
  public Set<Long> effectivePermissions(Set<Long> directRoleIds, PermissionCatalog catalog) {
    return directRoleIds.stream()
        .map(roleId -> effectiveRoles(Set.of(roleId)))
        .map(this::permissionsOf)
        .map(catalog::filterActivePermissions)
        .flatMap(Collection::stream)
        .collect(Collectors.toUnmodifiableSet());
  }

  /** 合并同一个直接角色及其全部有效祖先的权限。 */
  private Set<Long> permissionsOf(Set<Long> lineage) {
    return lineage.stream()
        .map(roles::get)
        .flatMap(role -> role.permissionIds().stream())
        .collect(Collectors.toSet());
  }
}
