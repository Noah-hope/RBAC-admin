package com.rbac2.unified.infrastructure.persistence;

import static com.rbac2.unified.infrastructure.persistence.entity.UserAccount.ACTIVE;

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
import com.rbac2.unified.service.shared.EffectiveAuthorization.PermissionState;
import com.rbac2.unified.service.shared.EffectiveAuthorization;
import java.util.HashMap;
import java.util.Map;
import java.util.Set;
import java.util.TreeSet;
import java.util.function.Function;
import java.util.stream.Collectors;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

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
      Map<Long, Set<Long>> parents,
      EffectiveAuthorization effective) {}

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
    Map<Long, Permission> catalog = permissions.findAll().stream()
        .collect(Collectors.toMap(Permission::getId, Function.identity()));
    Map<Long, BusinessApplication> apps = applications.findAll().stream()
        .collect(Collectors.toMap(BusinessApplication::getId, Function.identity()));
    Set<Long> enabledRoles = roleIndex.values().stream().filter(role -> ACTIVE.equals(role.getStatus()))
        .map(Role::getId).collect(Collectors.toSet());
    Set<Long> enabledApps = apps.values().stream().filter(app -> ACTIVE.equals(app.getStatus()))
        .map(BusinessApplication::getId).collect(Collectors.toSet());
    Map<Long, PermissionState> states = catalog.values().stream().collect(Collectors.toMap(Permission::getId,
        item -> new PermissionState(item.getApplicationId(), item.getParentId(), ACTIVE.equals(item.getStatus()))));
    return new Graph(roleIndex, catalog, apps, direct, parents,
        new EffectiveAuthorization(direct, parents, enabledRoles, enabledApps, states));
  }
}
