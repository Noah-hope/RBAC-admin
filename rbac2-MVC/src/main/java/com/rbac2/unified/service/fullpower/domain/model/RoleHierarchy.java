package com.rbac2.unified.service.fullpower.domain.model;

import com.rbac2.unified.service.port.error.BusinessException;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Collection;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;

/** 【GRASP 13.4 低耦合】角色图从直接角色追溯授权来源，计算有效权限时按组将权限编号交给目录筛选，应用和菜单状态由目录检查。 */
public final class RoleHierarchy {
  private final Map<Long, Role> roles;

  /** 按角色编号建立索引。 */
  public RoleHierarchy(Collection<Role> values) {
    roles = values.stream().collect(Collectors.toUnmodifiableMap(Role::getId, r -> r));
    roles.values().forEach(r -> validateInheritance(r.getId(), r.getParentIds()));
  }

  /** 直属父角色。 */
  public Set<Long> parentsOf(Long id) {
    return require(id).getParentIds();
  }

  /** 直属子角色。 */
  public Set<Long> childrenOf(Long id) {
    require(id);
    return roles.values().stream().filter(r -> r.getParentIds().contains(id))
        .map(Role::getId).collect(Collectors.toUnmodifiableSet());
  }

  /** 全部祖先，不含自身。 */
  public Set<Long> ancestorsOf(Long id) {
    return relatives(id, true);
  }

  /** 全部下级，不含自身。 */
  public Set<Long> descendantsOf(Long id) {
    return relatives(id, false);
  }

  private Set<Long> relatives(Long id, boolean upward) {
    Set<Long> seen = new HashSet<>();
    ArrayDeque<Long> pending = new ArrayDeque<>();
    pending.add(id);
    while (!pending.isEmpty()) {
      Long current = pending.removeFirst();
      for (Long next : upward ? parentsOf(current) : childrenOf(current)) {
        if (seen.add(next)) {
          pending.add(next);
        }
      }
    }
    return Set.copyOf(seen);
  }

  /** 在写入候选父角色前拒绝自环和间接环。 */
  public void validateInheritance(Long id, Set<Long> parents) {
    for (Long parent : parents) {
      require(parent);
      if (id != null && (id.equals(parent) || ancestorsOf(parent).contains(id))) {
        throw BusinessException.conflict("角色继承不能成环");
      }
    }
  }

  /** 停用角色截断该路径。 */
  public Set<Long> effectiveRoles(Set<Long> direct) {
    Set<Long> result = new HashSet<>();
    ArrayDeque<Long> pending = new ArrayDeque<>(direct);
    while (!pending.isEmpty()) {
      Role role = require(pending.removeFirst());
      if (role.isActive() && result.add(role.getId())) {
        pending.addAll(role.getParentIds());
      }
    }
    return Set.copyOf(result);
  }

  /** 按直接角色分别检查菜单归属，避免跨角色拼接按钮和菜单。 */
  public Set<Long> effectivePermissions(Set<Long> direct, PermissionCatalog catalog) {
    return direct.stream().flatMap(id -> catalog.filterActivePermissions(
        permissionsOf(effectiveRoles(Set.of(id)))).stream()).collect(Collectors.toUnmodifiableSet());
  }

  /** 检查每个角色配置的全部权限，包括暂时停用的配置。 */
  public void validateMenus(PermissionCatalog catalog) {
    for (Long id : roles.keySet()) {
      Set<Long> lineage = new HashSet<>(ancestorsOf(id));
      lineage.add(id);
      catalog.ensureMenusIncluded(permissionsOf(lineage));
    }
  }

  private Set<Long> permissionsOf(Set<Long> ids) {
    return ids.stream().flatMap(id -> require(id).getPermissionIds().stream()).collect(Collectors.toSet());
  }

  /** 查询用户的权限来源。管理者可查看失效配置，未指定应用时包含所有应用。 */
  public List<EffectivePermission> permissionSources(User user, PermissionCatalog catalog,
      boolean includeInactive, Long applicationId) {
    return collectPermissionSources(user.getRoleIds(), catalog, includeInactive, user.isActive(), applicationId);
  }

  /** 查询角色在指定应用中的权限来源，保留失效配置。 */
  public List<EffectivePermission> permissionSources(Long roleId, PermissionCatalog catalog, Long applicationId) {
    return collectPermissionSources(Set.of(roleId), catalog, true, true, applicationId);
  }

  /** 一项权限仅返回一次，存在有效路径时排除全部无效路径。 */
  public List<EffectivePermission> permissionSources(Set<Long> direct, PermissionCatalog catalog,
      boolean includeInactive) {
    return permissionSources(direct, catalog, includeInactive, true);
  }

  /** 停用用户保留所有配置路径，但没有生效的授权。 */
  public List<EffectivePermission> permissionSources(Set<Long> direct, PermissionCatalog catalog,
      boolean includeInactive, boolean enabled) {
    return collectPermissionSources(direct, catalog, includeInactive, enabled, null);
  }

  /** 按权限归属筛选应用，独立判断权限及其来源路径是否生效。 */
  private List<EffectivePermission> collectPermissionSources(Set<Long> direct, PermissionCatalog catalog,
      boolean includeInactive, boolean enabled, Long applicationId) {
    Map<Long, List<List<Long>>> configured = new LinkedHashMap<>();
    Map<Long, List<List<Long>>> active = new LinkedHashMap<>();
    for (Long start : direct.stream().sorted().toList()) {
      Set<Long> valid = enabled ? effectivePermissions(Set.of(start), catalog) : Set.of();
      collect(start, new ArrayList<>(), enabled, valid, configured, active);
    }
    return configured.entrySet().stream()
        .filter(e -> includeInactive || active.containsKey(e.getKey()))
        .filter(e -> applicationId == null || catalog.require(e.getKey()).belongsTo(applicationId))
        .map(e -> new EffectivePermission(e.getKey(), active.containsKey(e.getKey()),
            List.copyOf(active.getOrDefault(e.getKey(), e.getValue())))).toList();
  }

  /** 每条继承路径单独遍历，菱形继承不能按终点去重。 */
  private void collect(Long id, List<Long> path, boolean enabled, Set<Long> valid,
      Map<Long, List<List<Long>>> configured, Map<Long, List<List<Long>>> active) {
    Role role = require(id);
    path.add(id);
    boolean live = enabled && role.isActive();
    for (Long permission : role.getPermissionIds()) {
      List<Long> source = List.copyOf(path);
      configured.computeIfAbsent(permission, key -> new ArrayList<>()).add(source);
      if (live && valid.contains(permission)) {
        active.computeIfAbsent(permission, key -> new ArrayList<>()).add(source);
      }
    }
    for (Long parent : role.getParentIds().stream().sorted().toList()) {
      collect(parent, path, live, valid, configured, active);
    }
    path.removeLast();
  }

  /** 按权限聚合的来源路径。 */
  public record EffectivePermission(Long permissionId, boolean effective, List<List<Long>> rolePaths) {
  }

  /** 同时保留直接分配和继承两种来源，包括没有直接权限的角色。 */
  public List<Assignment> assignments(User user) {
    return assignments(user, true);
  }

  /** 管理者可见全部配置，本人只可见生效的角色和继承途径。 */
  public List<Assignment> assignments(User user, boolean includeInactive) {
    Set<Long> direct = user.getRoleIds();
    Set<Long> configuredInherited = new HashSet<>();
    Set<Long> activeParents = new HashSet<>();
    for (Long id : direct) {
      if (includeInactive) {
        configuredInherited.addAll(ancestorsOf(id));
      }
      if (user.isActive() && require(id).isActive()) {
        activeParents.addAll(parentsOf(id));
      }
    }
    Set<Long> effectiveInherited = effectiveRoles(activeParents);
    Set<Long> inherited = includeInactive ? configuredInherited : effectiveInherited;
    Set<Long> all = new HashSet<>(direct);
    all.addAll(inherited);
    return all.stream().sorted()
        .map(id -> new Assignment(id, direct.contains(id), inherited.contains(id),
            user.isActive() && require(id).isActive() && direct.contains(id) || effectiveInherited.contains(id),
            effectiveInherited.contains(id)))
        .filter(item -> includeInactive || item.effective())
        .toList();
  }

  /** 角色的配置来源和生效情况。 */
  public record Assignment(Long id, boolean direct, boolean inherited, boolean effective, boolean inheritedEffective) {
  }

  /** 在已加载的角色图中查找角色。 */
  public Role require(Long id) {
    Role role = roles.get(id);
    if (role == null) {
      throw BusinessException.notFound("角色不存在");
    }
    return role;
  }
}
