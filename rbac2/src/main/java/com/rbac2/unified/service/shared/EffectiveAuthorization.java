package com.rbac2.unified.service.shared;

import java.util.ArrayDeque;
import java.util.Collection;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import java.util.TreeSet;

/** 在同一份授权快照上区分配置关系和实际生效的继承路径。 */
public record EffectiveAuthorization(
    Map<Long, Set<Long>> direct,
    Map<Long, Set<Long>> parents,
    Set<Long> enabledRoles,
    Set<Long> enabledApplications,
    Map<Long, PermissionState> permissions) {

  /** 判定权限是否生效所需的应用、上级菜单和自身状态。 */
  public record PermissionState(long applicationId, Long parentId, boolean enabled) {}

  /** 配置互斥检查包含停用节点，实际授权只沿启用路径计算。 */
  public Set<Long> ancestors(Collection<Long> roleIds, boolean enabledOnly) {
    Set<Long> visited = new TreeSet<>();
    ArrayDeque<Long> pending = new ArrayDeque<>(roleIds);
    while (!pending.isEmpty()) {
      Long next = pending.removeFirst();
      if ((!enabledOnly || enabledRoles.contains(next)) && visited.add(next)) {
        pending.addAll(parents.getOrDefault(next, Set.of()));
      }
    }
    return visited;
  }

  /** 应用、权限和上级菜单同时启用时才可授予。 */
  public boolean available(long permissionId) {
    return available(permissionId, permissions, enabledApplications);
  }

  /** 只依赖权限目录和启用应用，供授权图与单应用查询共同使用。 */
  public static boolean available(long permissionId, Map<Long, PermissionState> permissions,
      Set<Long> enabledApplications) {
    PermissionState permission = permissions.get(permissionId);
    return permission != null && permission.enabled() && enabledApplications.contains(permission.applicationId())
        && (permission.parentId() == null || available(permission.parentId(), permissions, enabledApplications));
  }

  /** 将每项有效权限归到实际授予它的直接或继承角色。 */
  public Map<Long, Set<Long>> sources(Collection<Long> roleIds) {
    Map<Long, Set<Long>> result = new TreeMap<>();
    for (Long roleId : ancestors(roleIds, true)) {
      for (Long permission : direct.getOrDefault(roleId, Set.of())) {
        if (available(permission)) {
          result.computeIfAbsent(permission, id -> new TreeSet<>()).add(roleId);
        }
      }
    }
    return result;
  }
}
