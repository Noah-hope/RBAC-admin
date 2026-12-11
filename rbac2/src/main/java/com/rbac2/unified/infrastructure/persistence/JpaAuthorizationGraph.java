package com.rbac2.unified.infrastructure.persistence;

import com.rbac2.unified.infrastructure.persistence.entity.BusinessApplication;
import com.rbac2.unified.infrastructure.persistence.entity.Permission;
import com.rbac2.unified.infrastructure.persistence.entity.Role;
import com.rbac2.unified.infrastructure.persistence.entity.RoleInheritance;
import com.rbac2.unified.infrastructure.persistence.entity.RolePermission;
import com.rbac2.unified.infrastructure.persistence.mapper.ApplicationMapper;
import com.rbac2.unified.infrastructure.persistence.mapper.PermissionMapper;
import com.rbac2.unified.infrastructure.persistence.mapper.RoleInheritanceMapper;
import com.rbac2.unified.infrastructure.persistence.mapper.RoleMapper;
import com.rbac2.unified.infrastructure.persistence.mapper.RolePermissionMapper;
import com.rbac2.unified.infrastructure.security.AuthorizationIntegrity;
import java.util.ArrayDeque;
import java.util.Collection;
import java.util.HashMap;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import java.util.TreeSet;
import java.util.function.Function;
import java.util.stream.Collectors;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;
import static com.rbac2.unified.infrastructure.persistence.entity.UserAccount.ACTIVE;

/** 通过共享 JPA 读取并校验当前角色、权限与继承关系。 */
@Component
@RequiredArgsConstructor
public class JpaAuthorizationGraph {
  private final RoleMapper roles;
  private final RolePermissionMapper grants;
  private final RoleInheritanceMapper inheritance;
  private final PermissionMapper permissions;
  private final ApplicationMapper applications;
  private final AuthorizationIntegrity integrity;

  /** 一次授权检查的角色、应用和权限关系快照。 */
  public record Graph(
      Map<Long, Role> roles,
      Map<Long, Permission> permissions,
      Map<Long, BusinessApplication> applications,
      Map<Long, Set<Long>> direct,
      Map<Long, Set<Long>> parents) {

    /** 由启用角色出发，沿启用的继承链计算可达角色。 */
    public Set<Long> enabledAncestors(Collection<Long> roleIds) {
      Set<Long> visited = new TreeSet<>();
      ArrayDeque<Long> pending = new ArrayDeque<>(roleIds);
      while (!pending.isEmpty()) {
        Long next = pending.removeFirst();
        if (enabledRole(next) && visited.add(next)) {
          pending.addAll(parents.getOrDefault(next, Set.of()));
        }
      }
      return visited;
    }

    /** 角色存在且启用时，可以作为直接授权或继承来源。 */
    public boolean enabledRole(long id) {
      Role role = roles.get(id);
      return role != null && ACTIVE.equals(role.getStatus());
    }

    /** 权限、所属应用和父菜单均有效时，权限才可用。 */
    public boolean available(long permissionId) {
      Permission permission = permissions.get(permissionId);
      if (permission == null || !ACTIVE.equals(permission.getStatus())) {
        return false;
      }
      BusinessApplication application = applications.get(permission.getApplicationId());
      return application != null && ACTIVE.equals(application.getStatus())
          && (permission.getParentId() == null || available(permission.getParentId()));
    }

    /** 返回直接或继承取得的有效权限及其来源角色。 */
    public Map<Long, Set<Long>> sources(Collection<Long> roleIds) {
      Map<Long, Set<Long>> result = new TreeMap<>();
      for (Long roleId : enabledAncestors(roleIds)) {
        for (Long permission : direct.getOrDefault(roleId, Set.of())) {
          if (available(permission)) {
            result.computeIfAbsent(permission, id -> new TreeSet<>()).add(roleId);
          }
        }
      }
      return result;
    }
  }

  /** 批量加载关系并校验直接权限签名。 */
  public Graph load() {
    Map<Long, Set<Long>> direct = new HashMap<>();
    for (RolePermission grant : grants.findAll()) {
      direct.computeIfAbsent(grant.getRoleId(), id -> new TreeSet<>()).add(grant.getPermissionId());
    }
    Map<Long, Set<Long>> parents = new HashMap<>();
    for (RoleInheritance link : inheritance.findAll()) {
      parents.computeIfAbsent(link.getRoleId(), id -> new TreeSet<>()).add(link.getInheritedRoleId());
    }
    Map<Long, Role> roleIndex = roles.findAll().stream().collect(Collectors.toMap(Role::getId, Function.identity()));
    roleIndex.values().forEach(role -> integrity.verifyRole(role, direct.getOrDefault(role.getId(), Set.of())));
    return new Graph(roleIndex,
        permissions.findAll().stream().collect(Collectors.toMap(Permission::getId, Function.identity())),
        applications.findAll().stream().collect(Collectors.toMap(BusinessApplication::getId, Function.identity())),
        direct, parents);
  }
}
