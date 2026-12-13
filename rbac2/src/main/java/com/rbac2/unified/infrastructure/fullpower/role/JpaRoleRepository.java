package com.rbac2.unified.infrastructure.fullpower.role;

import static com.rbac2.unified.service.shared.ManagementFailure.Reason.DUPLICATE;

import com.rbac2.unified.infrastructure.persistence.JpaAuthorizationGraph;
import com.rbac2.unified.infrastructure.persistence.JpaAuthorizationGraph.Graph;
import com.rbac2.unified.infrastructure.persistence.UniqueConstraints;
import com.rbac2.unified.infrastructure.persistence.entity.Api;
import com.rbac2.unified.infrastructure.persistence.entity.ApiPermission;
import com.rbac2.unified.infrastructure.persistence.entity.BusinessApplication;
import com.rbac2.unified.infrastructure.persistence.entity.RoleInheritance;
import com.rbac2.unified.infrastructure.persistence.entity.RolePermission;
import com.rbac2.unified.infrastructure.persistence.mapper.ApiMapper;
import com.rbac2.unified.infrastructure.persistence.mapper.ApiPermissionMapper;
import com.rbac2.unified.infrastructure.persistence.mapper.ConstraintMemberMapper;
import com.rbac2.unified.infrastructure.persistence.mapper.RoleInheritanceMapper;
import com.rbac2.unified.infrastructure.persistence.mapper.RoleMapper;
import com.rbac2.unified.infrastructure.persistence.mapper.RolePermissionMapper;
import com.rbac2.unified.infrastructure.persistence.mapper.UserRoleMapper;
import com.rbac2.unified.infrastructure.security.AuthorizationIntegrity;
import com.rbac2.unified.service.fullpower.domain.model.Permission;
import com.rbac2.unified.service.fullpower.domain.model.ResourceStatus;
import com.rbac2.unified.service.fullpower.domain.model.Role;
import com.rbac2.unified.service.fullpower.domain.model.RoleHierarchy.Endpoint;
import com.rbac2.unified.service.fullpower.domain.model.RoleHierarchy.Selection;
import com.rbac2.unified.service.fullpower.domain.model.RoleHierarchy.Snapshot;
import com.rbac2.unified.service.fullpower.domain.model.RoleType;
import com.rbac2.unified.service.fullpower.domain.repository.RoleRepository;
import com.rbac2.unified.service.shared.ManagementFailure;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;
import lombok.RequiredArgsConstructor;
import org.springframework.context.annotation.Profile;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Repository;

/** 复用现有角色、继承关系和权限签名设施。 */
@Repository
@Profile("fullpower")
@RequiredArgsConstructor
public class JpaRoleRepository implements RoleRepository {
  private final JpaAuthorizationGraph graph;
  private final RoleMapper roles;
  private final RolePermissionMapper permissions;
  private final RoleInheritanceMapper inheritance;
  private final UserRoleMapper assignments;
  private final ConstraintMemberMapper constraints;
  private final ApiPermissionMapper links;
  private final ApiMapper apis;
  private final AuthorizationIntegrity integrity;

  /** 将校验过的授权图映射到领域快照。 */
  @Override
  public Snapshot snapshot() {
    Graph data = graph.load();
    Map<Long, Role> states = data.roles().values().stream().map(role -> Role.restore(role.getId(),
        RoleType.valueOf(role.getRoleType()), role.getName(), role.getDescription(), ResourceStatus.valueOf(role.getStatus()),
        data.direct().getOrDefault(role.getId(), Set.of()), data.parents().getOrDefault(role.getId(), Set.of()), null))
        .collect(Collectors.toMap(Role::id, item -> item));
    Map<Long, Permission> catalog = data.permissions().values().stream().map(permission -> {
      BusinessApplication app = data.applications().get(permission.getApplicationId());
      return new Permission(permission.getId(), permission.getName(), permission.getCode(),
          permission.getType(), permission.getParentId(), app.getId(), app.getCode(), app.getName(),
          data.effective().available(permission.getId()));
    }).collect(Collectors.toMap(Permission::id, item -> item));
    return new Snapshot(states, catalog);
  }

  /** 保留既有按 ID 升序的角色分页。 */
  @Override
  public Selection search(String keyword, String type, int page, int pageSize) {
    Page<com.rbac2.unified.infrastructure.persistence.entity.Role> found = roles.searchRoles(keyword, type, PageRequest.of(page - 1, pageSize));
    return new Selection(found.stream().map(com.rbac2.unified.infrastructure.persistence.entity.Role::getId).toList(), found.getTotalElements());
  }

  /** 持久化配置，名称冲突就地转换。 */
  @Override
  public long save(Role state) {
    com.rbac2.unified.infrastructure.persistence.entity.Role role = state.id() == null ? new com.rbac2.unified.infrastructure.persistence.entity.Role() : roles.findRoleForUpdate(state.id()).orElseThrow();
    boolean checkName = role.getId() == null || !role.getName().equals(state.name());
    role.setName(state.name());
    role.setDescription(state.description());
    role.setRoleType(state.type().name());
    role.setStatus(state.status().name());
    if (checkName) {
      try {
        roles.saveAndFlush(role);
      } catch (DataIntegrityViolationException error) {
        if (UniqueConstraints.violated(error, "uq_role_name")) {
          throw new ManagementFailure(DUPLICATE, "该角色名称已存在。");
        }
        throw error;
      }
    }
    long id = role.getId();
    List<RolePermission> grants = permissions.findByRoleIdOrderByPermissionIdAsc(id);
    Set<Long> oldGrants = grants.stream().map(RolePermission::getPermissionId).collect(Collectors.toSet());
    permissions.deleteAll(grants.stream().filter(link -> !state.directPermissionIds().contains(link.getPermissionId())).toList());
    permissions.saveAll(state.directPermissionIds().stream().filter(permission -> !oldGrants.contains(permission))
        .map(permission -> grant(id, permission)).toList());

    List<RoleInheritance> parents = inheritance.findByRoleId(id);
    Set<Long> oldParents = parents.stream().map(RoleInheritance::getInheritedRoleId).collect(Collectors.toSet());
    inheritance.deleteAll(parents.stream().filter(link -> !state.parentRoleIds().contains(link.getInheritedRoleId())).toList());
    inheritance.saveAll(state.parentRoleIds().stream().filter(parent -> !oldParents.contains(parent))
        .map(parent -> parent(id, parent)).toList());
    integrity.signRole(role);
    return id;
  }

  /** 状态变更不修改直接权限签名或继承关系。 */
  @Override
  public void changeStatus(long id, String status) {
    roles.findRoleForUpdate(id).orElseThrow().setStatus(status);
  }

  /** 查询受配置变化影响的直接持有者。 */
  @Override
  public List<Long> assignedUsers(Set<Long> roleIds) {
    return assignments.findUserIdsByRoleIdIn(roleIds);
  }

  /** 统计直接分配记录。 */
  @Override
  public long assignedCount(long id) {
    return assignments.countByRoleId(id);
  }

  /** 读取约束成员引用。 */
  @Override
  public boolean referencedByConstraint(long id) {
    return constraints.existsByRoleId(id);
  }

  /** 在通过引用检查后删除配置。 */
  @Override
  public void delete(long id) {
    permissions.deleteAll(permissions.findByRoleIdOrderByPermissionIdAsc(id));
    roles.deleteById(id);
  }

  /** 批量加载已登记 API，按权限归组。 */
  @Override
  public Map<Long, List<Endpoint>> endpoints(Set<Long> permissionIds) {
    List<ApiPermission> mappings = links.findByPermissionIdIn(permissionIds);
    Map<Long, Api> byId = apis.findAllById(mappings.stream().map(ApiPermission::getApiId).distinct().toList())
        .stream().collect(Collectors.toMap(Api::getId, item -> item));
    return mappings.stream().collect(Collectors.groupingBy(ApiPermission::getPermissionId,
        Collectors.mapping(link -> {
          Api api = byId.get(link.getApiId());
          return new Endpoint(api.getId(), api.getOperationId(), api.getHttpMethod(), api.getPath());
        }, Collectors.toList())));
  }

  private RolePermission grant(long roleId, long permissionId) {
    RolePermission row = new RolePermission();
    row.setRoleId(roleId);
    row.setPermissionId(permissionId);
    return row;
  }

  private RoleInheritance parent(long roleId, long parentId) {
    RoleInheritance row = new RoleInheritance();
    row.setRoleId(roleId);
    row.setInheritedRoleId(parentId);
    return row;
  }
}
