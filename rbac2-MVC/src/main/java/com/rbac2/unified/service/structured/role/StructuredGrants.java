package com.rbac2.unified.service.structured.role;

import com.rbac2.unified.infrastructure.persistence.entity.ApiEntity;
import com.rbac2.unified.infrastructure.persistence.entity.ApiPermissionEntity;
import com.rbac2.unified.infrastructure.persistence.entity.ApplicationEntity;
import com.rbac2.unified.infrastructure.persistence.entity.PermissionEntity;
import com.rbac2.unified.infrastructure.persistence.entity.RoleEntity;
import com.rbac2.unified.infrastructure.persistence.entity.UserEntity;
import com.rbac2.unified.infrastructure.persistence.entity.UserRoleEntity;
import com.rbac2.unified.infrastructure.persistence.repository.ApiJpaRepository;
import com.rbac2.unified.infrastructure.persistence.repository.ApiPermissionJpaRepository;
import com.rbac2.unified.infrastructure.persistence.repository.ApplicationJpaRepository;
import com.rbac2.unified.infrastructure.persistence.repository.PermissionJpaRepository;
import com.rbac2.unified.infrastructure.persistence.repository.RoleInheritanceJpaRepository;
import com.rbac2.unified.infrastructure.persistence.repository.RoleJpaRepository;
import com.rbac2.unified.infrastructure.persistence.repository.RolePermissionJpaRepository;
import com.rbac2.unified.infrastructure.persistence.repository.UserRoleJpaRepository;
import com.rbac2.unified.infrastructure.security.ProtectedData;
import com.rbac2.unified.service.port.common.PermissionGrantResult.AssociatedApi;
import com.rbac2.unified.service.port.common.PermissionGrantResult.Source;
import com.rbac2.unified.service.port.common.PermissionGrantResult;
import com.rbac2.unified.service.port.common.ResourceStatus;
import com.rbac2.unified.service.port.constraint.TargetType;
import com.rbac2.unified.service.port.error.BusinessException;
import com.rbac2.unified.service.port.user.query.PreviewMyAccessQuery;
import com.rbac2.unified.service.port.user.result.AccessPreviewResult;
import com.rbac2.unified.service.port.user.result.UserAuthorizationResult.AssignedRole;
import com.rbac2.unified.service.port.user.result.UserAuthorizationResult;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Predicate;
import java.util.stream.Collectors;
import lombok.RequiredArgsConstructor;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;

/** 单项鉴权只检查目标权限，授权详情按直接角色展开全部来源路径。 */
@Component
@RequiredArgsConstructor
@ConditionalOnProperty(name = "app.backend-strategy", havingValue = "structured", matchIfMissing = true)
public class StructuredGrants {
  private final RoleJpaRepository roleRepository;
  private final RoleInheritanceJpaRepository inheritanceRepository;
  private final RolePermissionJpaRepository rolePermissionRepository;
  private final PermissionJpaRepository permissionRepository;
  private final ApplicationJpaRepository applicationRepository;
  private final ApiJpaRepository apiRepository;
  private final ApiPermissionJpaRepository apiPermissionRepository;
  private final ProtectedData protection;
  private final UserRoleJpaRepository userRoles;

  /** 仅在约束校验失败时，批量查询本次冲突涉及的角色或权限名称。 */
  public Map<Long, String> constraintMemberNames(TargetType target, Set<Long> ids) {
    if (target == TargetType.UR) {
      return roleRepository.findAllById(ids).stream().collect(Collectors.toMap(RoleEntity::getId, RoleEntity::getName));
    }
    return permissionRepository.findAllById(ids).stream()
        .collect(Collectors.toMap(PermissionEntity::getId, PermissionEntity::getName));
  }

  /** 查询当前应用的完整有效授权。 */
  public UserAuthorizationResult current(UserEntity user, Long applicationId) {
    return describe(user, verifiedRoles(user), applicationId, false);
  }

  private Set<Long> verifiedRoles(UserEntity user) {
    Set<Long> direct = userRoles.findByUserIdIn(List.of(user.getId())).stream()
        .map(UserRoleEntity::getRoleId).collect(Collectors.toSet());
    protection.verify(user.getRoleSetMac(), protection.roles(user.getId(), direct));
    return direct;
  }

  /** 按应用和权限标识检查单项权限，登录与会话内鉴权共用。 */
  public boolean hasPermission(UserEntity user, Long applicationId, String code) {
    return permissionRepository.findByApplicationIdAndCode(applicationId, code)
        .map(permission -> hasAny(user, applicationId, List.of(permission)))
        .orElse(false);
  }

  /** 只读取指定接口的关联权限，拥有任一有效权限即可访问。 */
  public boolean canAccessApi(UserEntity user, Long applicationId, String operationId) {
    return apiRepository.findByApplicationIdAndOperationId(applicationId, operationId).map(api -> {
      List<Long> ids = apiPermissionRepository.findByApiIdIn(List.of(api.getId())).stream()
          .map(ApiPermissionEntity::getPermissionId).toList();
      return !ids.isEmpty() && hasAny(user, applicationId, permissionRepository.findAllById(ids));
    }).orElse(false);
  }

  /** 每个直接角色独立判断菜单与按钮的归属，不跨直接角色拼接授权。 */
  private boolean hasAny(UserEntity user, Long applicationId, List<PermissionEntity> candidates) {
    if (user.getStatus() != ResourceStatus.ACTIVE || applicationRepository.findById(applicationId)
        .filter(app -> app.getStatus() == ResourceStatus.ACTIVE).isEmpty()) {
      return false;
    }
    List<PermissionEntity> targets = candidates.stream()
        .filter(p -> applicationId.equals(p.getApplicationId()) && p.getStatus() == ResourceStatus.ACTIVE)
        .toList();
    if (targets.isEmpty()) {
      return false;
    }
    Set<Long> direct = verifiedRoles(user);
    if (direct.isEmpty()) {
      return false;
    }
    Set<Long> menuIds = targets.stream().filter(p -> p.getParentId() != null)
        .map(PermissionEntity::getParentId).collect(Collectors.toSet());
    Map<Long, PermissionEntity> menus = new HashMap<>();
    if (!menuIds.isEmpty()) {
      permissionRepository.findAllById(menuIds).forEach(menu -> menus.put(menu.getId(), menu));
    }

    Map<Long, RoleEntity> roles = new HashMap<>();
    Map<Long, List<Long>> parents = new HashMap<>();
    loadRoleHierarchy(direct, roles, parents);
    // 签名覆盖各角色的完整直接权限集合，不能只用目标权限验签。
    Map<Long, Set<Long>> grants = verifiedGrants(roles, roles.keySet());
    for (Long start : direct) {
      Set<Long> active = activeRoles(Set.of(start), roles, parents);
      Predicate<Long> held = id -> active.stream().anyMatch(role -> grants.get(role).contains(id));
      if (targets.stream().anyMatch(p -> held.test(p.getId()) && menuAvailable(p, held, menus))) {
        return true;
      }
    }
    return false;
  }

  /** 逐层批量加载可达角色，停用角色不再向上继承，公共祖先只加载一次。 */
  private void loadRoleHierarchy(Set<Long> direct, Map<Long, RoleEntity> roles, Map<Long, List<Long>> parents) {
    Set<Long> pending = new HashSet<>(direct);
    while (!pending.isEmpty()) {
      List<RoleEntity> level = roleRepository.findAllById(pending);
      pending.clear();
      Set<Long> active = new HashSet<>();
      for (RoleEntity role : level) {
        roles.put(role.getId(), role);
        if (role.getStatus() == ResourceStatus.ACTIVE) {
          active.add(role.getId());
        }
      }
      if (!active.isEmpty()) {
        inheritanceRepository.findByRoleIdIn(active).forEach(link -> {
          parents.computeIfAbsent(link.getRoleId(), key -> new ArrayList<>()).add(link.getParentRoleId());
          if (!roles.containsKey(link.getParentRoleId())) {
            pending.add(link.getParentRoleId());
          }
        });
      }
    }
  }

  /** 独立按钮无需菜单，其他按钮必须在同一授权范围内拥有启用的所属菜单。 */
  private boolean menuAvailable(PermissionEntity permission, Predicate<Long> held, Map<Long, PermissionEntity> permissions) {
    Long parentId = permission.getParentId();
    if (parentId == null) {
      return true;
    }
    PermissionEntity menu = permissions.get(parentId);
    return held.test(parentId) && menu != null && menu.getStatus() == ResourceStatus.ACTIVE
        && permission.getApplicationId().equals(menu.getApplicationId());
  }

  /** 配置父角色或分配用户角色前确认所有角色存在。 */
  public void requireRoles(Set<Long> roleIds) {
    if (!roleIds.isEmpty() && roleRepository.findAllById(roleIds).size() != roleIds.size()) {
      throw BusinessException.notFound("角色不存在");
    }
  }

  /** 约束计算只需要有效角色，不展开全部来源。 */
  public Map<Long, Set<Long>> effectiveRoles(Map<Long, Set<Long>> assignments) {
    Map<Long, RoleEntity> roles = roles();
    Map<Long, List<Long>> parents = parents();
    Map<Long, Set<Long>> result = new HashMap<>();
    assignments.forEach((user, direct) -> result.put(user, activeRoles(direct, roles, parents)));
    return result;
  }

  private Set<Long> activeRoles(Set<Long> direct, Map<Long, RoleEntity> roles, Map<Long, List<Long>> parents) {
    Set<Long> active = new HashSet<>();
    ArrayDeque<Long> pending = new ArrayDeque<>(direct);
    while (!pending.isEmpty()) {
      Long id = pending.removeFirst();
      if (roles.get(id).getStatus() == ResourceStatus.ACTIVE && active.add(id)) {
        pending.addAll(parents.getOrDefault(id, List.of()));
      }
    }
    return active;
  }

  /** 预览本人在目标应用的登录资格和可调用接口。 */
  public AccessPreviewResult preview(UserEntity user, Set<Long> direct, PreviewMyAccessQuery query) {
    ApplicationEntity app = applicationRepository.findByCode(query.applicationCode())
        .orElseThrow(() -> BusinessException.notFound("应用不存在"));
    List<PermissionGrantResult> permissions = describe(user, direct, app.getId(), false).permissions();
    boolean login = permissions.stream().anyMatch(p -> "application:login".equals(p.code()));
    List<String> operations = permissions.stream().flatMap(p -> p.apis().stream())
        .map(AssociatedApi::operationId)
        .filter(id -> query.operationId() == null || query.operationId().equals(id))
        .distinct().sorted().toList();
    return new AccessPreviewResult(login, operations);
  }

  /** 查询用户授权，停用账号仅保留管理端可见的配置来源。 */
  public UserAuthorizationResult describe(UserEntity user, Set<Long> directRoleIds, Long applicationId,
      boolean management) {
    return describe(directRoleIds, applicationId, management, user.getStatus() == ResourceStatus.ACTIVE);
  }

  /** 按起始角色展开路径，分别汇总角色状态与权限来源。 */
  public UserAuthorizationResult describe(Set<Long> directRoleIds, Long applicationId, boolean management,
      boolean enabled) {
    Map<Long, ApplicationEntity> applications = applicationRepository.findAll().stream()
        .collect(Collectors.toMap(ApplicationEntity::getId, app -> app));
    if (applicationId != null && !applications.containsKey(applicationId)) {
      throw BusinessException.notFound("应用不存在");
    }
    Map<Long, RoleEntity> roles = roles();
    List<Path> paths = collectRolePaths(directRoleIds, enabled, roles);
    List<AssignedRole> assigned = buildAssignedRoles(paths, roles, directRoleIds, management);
    Map<Long, PermissionEntity> permissions = permissionsById();
    PermissionSources sources = collectPermissionSources(paths, roles, permissions, applications, applicationId);
    return new UserAuthorizationResult(assigned, buildPermissionGrants(sources, permissions, applications, management));
  }

  /** 保留每条继承路径，停用节点之后的路径仅用于回显配置。 */
  private List<Path> collectRolePaths(Set<Long> directRoleIds, boolean enabled, Map<Long, RoleEntity> roles) {
    Map<Long, List<Long>> parents = parents();
    List<Path> paths = new ArrayList<>();
    for (Long start : directRoleIds.stream().sorted().toList()) {
      expand(start, new ArrayList<>(), enabled, roles, parents, paths);
    }
    return paths;
  }

  /** 同一个角色可能既由用户直接持有，也由其他角色继承。 */
  private List<AssignedRole> buildAssignedRoles(List<Path> paths, Map<Long, RoleEntity> roles,
      Set<Long> directRoleIds, boolean management) {
    Map<Long, List<Path>> byRole = paths.stream().collect(Collectors.groupingBy(Path::end));
    return byRole.entrySet().stream().sorted(Map.Entry.comparingByKey()).map(entry -> {
      Long roleId = entry.getKey();
      List<Path> all = entry.getValue();
      boolean inheritedActive = all.stream().anyMatch(path -> path.inherited() && path.active());
      return new AssignedRole(roleId, roles.get(roleId).getName(), directRoleIds.contains(roleId),
          management ? all.stream().anyMatch(Path::inherited) : inheritedActive,
          all.stream().anyMatch(Path::active), inheritedActive);
    }).filter(role -> management || role.effective()).toList();
  }

  /** 分别保留配置路径和有效路径，供管理端与本人查询选择。 */
  private PermissionSources collectPermissionSources(List<Path> paths, Map<Long, RoleEntity> roles,
      Map<Long, PermissionEntity> permissions, Map<Long, ApplicationEntity> applications, Long applicationId) {
    Set<Long> roleIds = paths.stream().map(Path::end).collect(Collectors.toSet());
    Map<Long, Set<Long>> grants = verifiedGrants(roles, roleIds);
    Map<Long, List<Source>> configured = new HashMap<>();
    Map<Long, List<Source>> effective = new HashMap<>();
    // 菜单可以通过同一起始角色的另一条路径获得，不能跨直接角色拼接。
    Map<Long, Set<Long>> reachable = new HashMap<>();
    for (Path path : paths) {
      if (path.active()) {
        reachable.computeIfAbsent(path.start(), key -> new HashSet<>()).addAll(grants.get(path.end()));
      }
    }
    for (Path path : paths) {
      Source source = new Source(path.end(), roles.get(path.end()).getName(), path.ids());
      for (Long permissionId : grants.get(path.end())) {
        PermissionEntity permission = permissions.get(permissionId);
        Long ownerId = permission.getApplicationId();
        if (applicationId != null && !applicationId.equals(ownerId)) {
          continue;
        }
        configured.computeIfAbsent(permissionId, key -> new ArrayList<>()).add(source);
        if (path.active() && applications.get(ownerId).getStatus() == ResourceStatus.ACTIVE
            && permission.getStatus() == ResourceStatus.ACTIVE
            && menuAvailable(permission, reachable.get(path.start())::contains, permissions)) {
          effective.computeIfAbsent(permissionId, key -> new ArrayList<>()).add(source);
        }
      }
    }
    return new PermissionSources(configured, effective);
  }

  /** 权限按 ID 去重，仅在没有有效路径时向管理端返回所有配置路径。 */
  private List<PermissionGrantResult> buildPermissionGrants(PermissionSources sources,
      Map<Long, PermissionEntity> permissions, Map<Long, ApplicationEntity> applications, boolean management) {
    Set<Long> visible = management ? sources.configured().keySet() : sources.effective().keySet();
    Map<Long, List<AssociatedApi>> apis = associatedApis(visible);
    return visible.stream().sorted().map(permissionId -> {
      PermissionEntity permission = permissions.get(permissionId);
      ApplicationEntity app = applications.get(permission.getApplicationId());
      List<Source> paths = sources.effective().getOrDefault(permissionId, sources.configured().get(permissionId));
      return new PermissionGrantResult(permissionId, app.getId(), app.getName(), permission.getName(),
          permission.getCode(), sources.effective().containsKey(permissionId), paths,
          apis.getOrDefault(permissionId, List.of()));
    }).toList();
  }

  private Map<Long, List<AssociatedApi>> associatedApis(Set<Long> ids) {
    if (ids.isEmpty()) {
      return Map.of();
    }
    List<ApiPermissionEntity> links = apiPermissionRepository.findByPermissionIdIn(ids);
    Map<Long, ApiEntity> apis = apiRepository.findAllById(links.stream().map(ApiPermissionEntity::getApiId)
        .distinct().toList()).stream().collect(Collectors.toMap(ApiEntity::getId, api -> api));
    Map<Long, List<AssociatedApi>> result = new HashMap<>();
    for (ApiPermissionEntity link : links) {
      ApiEntity api = apis.get(link.getApiId());
      result.computeIfAbsent(link.getPermissionId(), key -> new ArrayList<>())
          .add(new AssociatedApi(api.getOperationId(), api.getHttpMethod(), api.getPath()));
    }
    return result;
  }

  private Map<Long, Set<Long>> verifiedGrants(Map<Long, RoleEntity> roles, Set<Long> ids) {
    Map<Long, Set<Long>> result = new HashMap<>();
    ids.forEach(id -> result.put(id, new HashSet<>()));
    if (!ids.isEmpty()) {
      rolePermissionRepository.findByRoleIdIn(ids).forEach(link -> result.get(link.getRoleId()).add(link.getPermissionId()));
      result.forEach((id, permissions) -> protection.verify(roles.get(id).getPermissionSetMac(),
          protection.permissions(id, permissions)));
    }
    return result;
  }

  /** 仅返回验签后的直接授权，用于 RP 基数校验和名额查询。 */
  public Map<Long, Set<Long>> directPermissionsByRole() {
    Map<Long, RoleEntity> roles = roles();
    return verifiedGrants(roles, roles.keySet());
  }

  /** 对所有配置路径检查继承环和按钮的菜单归属，停用角色也须保持配置合法。 */
  public void validateRoleConfiguration(Map<Long, Set<Long>> direct) {
    Map<Long, List<Long>> parents = parents();
    Map<Long, PermissionEntity> permissions = permissionsById();
    for (Long roleId : direct.keySet()) {
      Set<Long> configured = new HashSet<>();
      collectConfiguredPermissions(roleId, new HashSet<>(), parents, direct, configured);
      for (Long permissionId : configured) {
        Long menuId = permissions.get(permissionId).getParentId();
        if (menuId != null && !configured.contains(menuId)) {
          throw BusinessException.conflict("按钮权限缺少所属菜单");
        }
      }
    }
  }

  /** RP 互斥和共现按每个角色的直接及继承有效权限判断。 */
  public Map<Long, Set<Long>> effectivePermissionsByRole(Map<Long, Set<Long>> direct) {
    Map<Long, RoleEntity> roles = roles();
    Map<Long, List<Long>> parents = parents();
    Map<Long, PermissionEntity> permissions = permissionsById();
    Set<Long> activeApplications = applicationRepository.findAll().stream()
        .filter(app -> app.getStatus() == ResourceStatus.ACTIVE)
        .map(ApplicationEntity::getId).collect(Collectors.toSet());
    Map<Long, Set<Long>> effective = new HashMap<>();
    for (Long roleId : direct.keySet()) {
      Set<Long> granted = new HashSet<>();
      for (Long activeRoleId : activeRoles(Set.of(roleId), roles, parents)) {
        granted.addAll(direct.get(activeRoleId));
      }
      Set<Long> permissionIds = granted.stream().map(permissions::get)
          .filter(permission -> permission.getStatus() == ResourceStatus.ACTIVE)
          .filter(permission -> activeApplications.contains(permission.getApplicationId()))
          .filter(permission -> menuAvailable(permission, granted::contains, permissions))
          .map(PermissionEntity::getId).collect(Collectors.toSet());
      effective.put(roleId, permissionIds);
    }
    return effective;
  }

  /** 使用当前路径判环，允许不同分支继承同一角色。 */
  private void collectConfiguredPermissions(Long roleId, Set<Long> path, Map<Long, List<Long>> parents,
      Map<Long, Set<Long>> direct, Set<Long> configured) {
    if (!path.add(roleId)) {
      throw BusinessException.conflict("角色继承不能成环");
    }
    configured.addAll(direct.get(roleId));
    for (Long parentId : parents.getOrDefault(roleId, List.of())) {
      collectConfiguredPermissions(parentId, path, parents, direct, configured);
    }
    path.remove(roleId);
  }

  private Map<Long, PermissionEntity> permissionsById() {
    return permissionRepository.findAll().stream()
        .collect(Collectors.toMap(PermissionEntity::getId, permission -> permission));
  }

  private Map<Long, RoleEntity> roles() {
    return roleRepository.findAll().stream().collect(Collectors.toMap(RoleEntity::getId, role -> role));
  }

  private Map<Long, List<Long>> parents() {
    Map<Long, List<Long>> result = new HashMap<>();
    inheritanceRepository.findAll().forEach(link -> result.computeIfAbsent(link.getRoleId(),
        key -> new ArrayList<>()).add(link.getParentRoleId()));
    return result;
  }

  private void expand(Long id, List<Long> path, boolean enabled, Map<Long, RoleEntity> roles,
      Map<Long, List<Long>> parents, List<Path> paths) {
    if (path.contains(id)) {
      throw BusinessException.conflict("角色继承不能成环");
    }
    path.add(id);
    boolean active = enabled && roles.get(id).getStatus() == ResourceStatus.ACTIVE;
    paths.add(new Path(List.copyOf(path), active));
    for (Long parent : parents.getOrDefault(id, List.of())) {
      expand(parent, path, active, roles, parents, paths);
    }
    path.removeLast();
  }

  /** 同一权限按配置和生效情况分别汇总的来源。 */
  private record PermissionSources(Map<Long, List<Source>> configured, Map<Long, List<Source>> effective) {
  }

  /** 从起始角色到当前角色的继承路径。 */
  private record Path(List<Long> ids, boolean active) {
    Long start() {
      return ids.getFirst();
    }

    Long end() {
      return ids.getLast();
    }

    boolean inherited() {
      return ids.size() > 1;
    }
  }
}
