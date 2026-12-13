package com.rbac2.unified.service.fullpower.domain.model;

import static com.rbac2.unified.service.shared.ManagementFailure.Reason.CONFLICT;
import static com.rbac2.unified.service.shared.ManagementFailure.Reason.FORBIDDEN;
import static com.rbac2.unified.service.shared.ManagementFailure.Reason.INVALID_REQUEST;
import static com.rbac2.unified.service.shared.ManagementFailure.Reason.NOT_FOUND;
import static com.rbac2.unified.service.shared.ManagementFailure.Reason.REFERENCE_CONFLICT;

import com.rbac2.unified.service.fullpower.domain.repository.RoleRepository;
import com.rbac2.unified.service.shared.ManagementFailure;
import com.rbac2.unified.service.shared.SessionUser;
import java.util.ArrayDeque;
import java.util.Collection;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import java.util.TreeSet;
import lombok.RequiredArgsConstructor;

/** 基于角色关系图验证新增、继承变更和删除。 */
@RequiredArgsConstructor
public final class RoleHierarchy {
  public static final String BUSINESS = RoleType.BUSINESS.name();
  public static final String ACTIVE = ResourceStatus.ACTIVE.name();

  private final Snapshot graph;
  private final PermissionCatalog catalog;

  /** 同一时刻的角色及权限配置。 */
  public record Snapshot(Map<Long, Role> roles, Map<Long, Permission> permissions) {}

  /** 将角色与同一份权限快照配对。 */
  public static RoleHierarchy from(Snapshot snapshot) {
    return new RoleHierarchy(snapshot, new PermissionCatalog(snapshot.permissions()));
  }

  /** 取得指定角色。 */
  public Role require(long id) {
    Role state = graph.roles().get(id);
    if (state == null) {
      throw new ManagementFailure(NOT_FOUND, "角色不存在。");
    }
    return state;
  }

  /** 角色的直接子角色。 */
  public Set<Long> children(long id) {
    Set<Long> children = new TreeSet<>();
    graph.roles().forEach((roleId, role) -> {
      if (role.parentRoleIds().contains(id)) {
        children.add(roleId);
      }
    });
    return children;
  }

  /** 自身与受继承变更影响的所有后代。 */
  public Set<Long> descendants(long id) {
    Set<Long> found = new TreeSet<>();
    ArrayDeque<Long> pending = new ArrayDeque<>(List.of(id));
    while (!pending.isEmpty()) {
      long next = pending.removeFirst();
      if (found.add(next)) {
        pending.addAll(children(next));
      }
    }
    return found;
  }

  /** 按是否启用遍历继承链，构建权限到来源角色的映射。 */
  public Map<Long, Set<Long>> sources(Collection<Long> ids, boolean enabledOnly) {
    Map<Long, Set<Long>> sources = new TreeMap<>();
    for (Long id : ancestors(ids, enabledOnly)) {
      for (Long permission : graph.roles().get(id).directPermissionIds()) {
        Permission entry = graph.permissions().get(permission);
        if (!enabledOnly || entry != null && entry.available()) {
          sources.computeIfAbsent(permission, ignored -> new TreeSet<>()).add(id);
        }
      }
    }
    return sources;
  }

  /** 校验新建角色的候选父角色和菜单依赖。 */
  public void validateNew(Role proposed) {
    validateSelection(proposed, Set.of());
    Set<Long> effective = new TreeSet<>(sources(proposed.parentRoleIds(), true).keySet());
    effective.addAll(proposed.directPermissionIds());
    catalog.ensureMenusIncluded(effective, proposed.name());
  }

  /** 对更新后的图校验环路与所有后代的菜单依赖。 */
  public void validateUpdate(Role proposed) {
    Role old = editable(proposed.id());
    validateSelection(proposed, old.directPermissionIds());
    if (ancestors(proposed.parentRoleIds(), false).contains(proposed.id())) {
      throw new ManagementFailure(INVALID_REQUEST, "不能继承自身或形成循环继承。");
    }
    Map<Long, Role> roles = new HashMap<>(graph.roles());
    roles.put(proposed.id(), proposed);
    RoleHierarchy updated = from(new Snapshot(roles, graph.permissions()));
    for (long id : descendants(proposed.id())) {
      updated.catalog.ensureMenusIncluded(updated.sources(List.of(id), true).keySet(), updated.require(id).name());
    }
  }

  /** 系统预置角色只读。 */
  public Role editable(long id) {
    Role role = graph.roles().get(id);
    if (role == null) {
      throw new ManagementFailure(NOT_FOUND, "业务角色不存在。");
    }
    if (role.type() != RoleType.BUSINESS) {
      throw new ManagementFailure(FORBIDDEN, "预置管理角色只读，不能修改或删除。");
    }
    return role;
  }

  /** 拒绝删除仍有用户、继承或约束关联的角色。 */
  public void validateRemoval(Role role, long users, boolean constrained) {
    if (users > 0) {
      throw new ManagementFailure(CONFLICT, "该角色仍关联 " + users + " 个用户，请先撤销用户关联。");
    }
    if (!role.parentRoleIds().isEmpty() || !children(role.id()).isEmpty()) {
      throw new ManagementFailure(CONFLICT, "该角色仍存在父角色或子角色，请先解除继承关系。");
    }
    if (constrained) {
      throw new ManagementFailure(REFERENCE_CONFLICT, "该角色仍被约束规则引用。");
    }
  }

  /** 查找权限展示所需的目录项。 */
  public Permission permission(long id) {
    return graph.permissions().get(id);
  }

  /** 只从直接父角色出发，区分直接持有和被另一个角色继承。 */
  public Set<Long> inherited(Collection<Long> direct, boolean enabledOnly) {
    List<Long> parents = direct.stream().map(this::require)
        .filter(role -> !enabledOnly || role.status() == ResourceStatus.ACTIVE)
        .flatMap(role -> role.parentRoleIds().stream()).toList();
    return ancestors(parents, enabledOnly);
  }

  /** 提供账号默认授权所需的权限目录。 */
  public Collection<Permission> permissions() {
    return graph.permissions().values();
  }

  private void validateSelection(Role state, Set<Long> existing) {
    catalog.ensureAllExist(state.directPermissionIds());
    for (long parent : state.parentRoleIds()) {
      Role role = graph.roles().get(parent);
      if (role == null || role.type() != RoleType.BUSINESS) {
        throw new ManagementFailure(INVALID_REQUEST, "父角色必须是当前存在的业务角色。");
      }
    }
    Set<Long> inherited = sources(state.parentRoleIds(), true).keySet();
    for (long id : state.directPermissionIds()) {
      if (!existing.contains(id) && inherited.contains(id)) {
        throw new ManagementFailure(INVALID_REQUEST,
            "权限「" + permission(id).name() + "」已通过继承获得，不能新增重复直接配置。");
      }
    }
  }

  /** 由直接角色出发查询配置或生效的继承链。 */
  public Set<Long> ancestors(Collection<Long> ids, boolean enabledOnly) {
    Set<Long> visited = new TreeSet<>();
    ArrayDeque<Long> pending = new ArrayDeque<>(ids);
    while (!pending.isEmpty()) {
      long id = pending.removeFirst();
      Role role = graph.roles().get(id);
      if ((!enabledOnly || role.status() == ResourceStatus.ACTIVE) && visited.add(id)) {
        pending.addAll(role.parentRoleIds());
      }
    }
    return visited;
  }

  /** 角色及其有效权限与子角色。 */
  public record Summary(Role role, Set<Long> effective, Set<Long> children) {}

  /** 角色列表和本次查询快照。 */
  public record Page(List<Summary> roles, RoleHierarchy graph, long total) {}

  /** 角色配置、分配人数和权限来源。 */
  public record Details(Summary summary, RoleHierarchy graph, Map<Long, Set<Long>> effective,
                        Set<Long> inherited, long assigned, List<Grant> grants) {
    /** 直接权限和继承权限可同时命中，全部来源都参与展示。 */
    public List<EffectivePermission> effectivePermissions() {
      return effective.entrySet().stream().map(entry -> new EffectivePermission(entry.getKey(),
          Acquisition.of(summary.role().directPermissionIds().contains(entry.getKey()), inherited.contains(entry.getKey())),
          entry.getValue())).toList();
    }
  }

  /** 权限生效状态、来源及绑定接口。 */
  public record Grant(Permission permission, boolean enabled, List<Long> direct, List<Long> inherited,
                      boolean accountDefault, List<RoleHierarchy.Endpoint> endpoints) {}

  /** 区分直接、继承和实际生效的角色。 */
  public record Assignment(Role role, boolean direct, boolean inherited, boolean effectiveInherited,
                           boolean effective) {}

  /** 账号的角色及权限来源。 */
  public record Authorization(RoleHierarchy graph, List<Assignment> roles, List<Grant> grants) {}

  /** 限制部门管理员可检索的角色类型。 */
  public static String visibleType(SessionUser actor, String type) {
    actor.requireAdministrator();
    if (actor.totalAdmin()) {
      return type;
    }
    requireBusiness(type == null ? BUSINESS : type);
    return BUSINESS;
  }

  /** 计算本页角色的继承关系和有效权限。 */
  public Page summaries(Selection selection) {
    List<Summary> rows = selection.ids().stream().map(id -> new Summary(require(id),
        sources(List.of(id), true).keySet(), children(id))).toList();
    return new Page(rows, this, selection.total());
  }

  /** 部门管理员只能查看业务角色。 */
  public Details get(SessionUser actor, long id, RoleRepository roles) {
    actor.requireAdministrator();
    Role role = require(id);
    if (!actor.totalAdmin()) {
      requireBusiness(role.type().name());
    }
    return details(role, roles);
  }

  /** 审批候选角色与角色详情共用同一套有效权限计算。 */
  public Details details(Role role, RoleRepository roles) {
    Map<Long, Set<Long>> sources = this.sources(List.of(role.id()), true);
    Summary summary = new Summary(role, sources.keySet(), this.children(role.id()));
    return new Details(summary, this, sources, this.sources(role.parentRoleIds(), true).keySet(),
        roles.assignedCount(role.id()), grants(roles, Set.of(role.id()),
            this.sources(List.of(role.id()), false), sources, false));
  }

  /** 管理员可查看已停用的账号或角色保留的授权配置。 */
  public Authorization configured(Set<Long> direct, boolean active, RoleRepository roles) {
    Map<Long, Set<Long>> enabled = active ? this.sources(direct, true) : Map.of();
    return authorization(roles, direct, active, false, this.sources(direct, false), enabled);
  }

  /** 本人权限与菜单使用同一份已生效的权限来源。 */
  public Authorization personal(RoleRepository roles, Set<Long> direct, Map<Long, Set<Long>> enabled) {
    return authorization(roles, direct, true, true, enabled, enabled);
  }

  private Authorization authorization(RoleRepository roles, Set<Long> direct, boolean active, boolean effectiveOnly,
                                      Map<Long, Set<Long>> configured, Map<Long, Set<Long>> enabled) {
    Set<Long> effective = active ? this.ancestors(direct, true) : Set.of();
    Set<Long> visible = effectiveOnly ? effective : this.ancestors(direct, false);
    Set<Long> inherited = this.inherited(direct, false);
    Set<Long> effectiveInherited = active ? this.inherited(direct, true) : Set.of();
    List<Assignment> assignments = visible.stream().map(id -> new Assignment(this.require(id), direct.contains(id),
        inherited.contains(id), effectiveInherited.contains(id), effective.contains(id))).toList();
    return new Authorization(this, assignments, grants(roles, direct, configured, enabled, active));
  }

  private List<Grant> grants(RoleRepository roles, Set<Long> direct, Map<Long, Set<Long>> configured,
                             Map<Long, Set<Long>> active, boolean accountDefaults) {
    Set<Long> defaults = new TreeSet<>();
    if (accountDefaults) {
      this.permissions().stream().filter(permission -> permission.available()
          && "permission-center".equals(permission.applicationCode())
          && Set.of("permission:viewOwn", "request:submit", "request:withdraw").contains(permission.code()))
          .map(Permission::id).forEach(defaults::add);
    }
    Set<Long> ids = new TreeSet<>(configured.keySet());
    ids.addAll(defaults);
    Map<Long, List<RoleHierarchy.Endpoint>> endpoints = roles.endpoints(ids);
    return ids.stream().map(id -> {
      boolean accountDefault = defaults.contains(id);
      boolean enabled = active.containsKey(id) || accountDefault;
      Set<Long> visible = enabled ? active.getOrDefault(id, Set.of()) : configured.get(id);
      return new Grant(this.permission(id), enabled, visible.stream().filter(direct::contains).toList(),
          visible.stream().filter(source -> !direct.contains(source)).toList(), accountDefault,
          endpoints.getOrDefault(id, List.of()));
    }).toList();
  }

  private static void requireBusiness(String type) {
    if (!BUSINESS.equals(type)) {
      throw new ManagementFailure(FORBIDDEN, "部门管理员只能查询业务角色。");
    }
  }

  /** 分页查询的角色 ID 及匹配总量。 */
  public record Selection(List<Long> ids, long total) {}

  /** 已登记的权限关联接口。 */
  public record Endpoint(long id, String operationId, String method, String path) {}
}
