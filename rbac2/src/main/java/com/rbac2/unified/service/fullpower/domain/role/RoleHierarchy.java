package com.rbac2.unified.service.fullpower.domain.role;

import com.rbac2.unified.service.fullpower.domain.role.RoleRepository.Permission;
import com.rbac2.unified.service.fullpower.domain.role.RoleRepository.Snapshot;
import com.rbac2.unified.service.fullpower.domain.role.RoleRepository.State;
import com.rbac2.unified.service.shared.ManagementFailure;
import java.util.ArrayDeque;
import java.util.Collection;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import java.util.TreeSet;
import lombok.RequiredArgsConstructor;
import static com.rbac2.unified.service.shared.ManagementFailure.Reason.CONFLICT;
import static com.rbac2.unified.service.shared.ManagementFailure.Reason.FORBIDDEN;
import static com.rbac2.unified.service.shared.ManagementFailure.Reason.INVALID_REQUEST;
import static com.rbac2.unified.service.shared.ManagementFailure.Reason.NOT_FOUND;
import static com.rbac2.unified.service.shared.ManagementFailure.Reason.REFERENCE_CONFLICT;

/** 基于角色关系图验证新增、继承变更和删除。 */
@RequiredArgsConstructor
public final class RoleHierarchy {
  public static final String BUSINESS = "BUSINESS";
  public static final String ACTIVE = "ACTIVE";

  private final Snapshot graph;

  /** 取得指定角色。 */
  public State require(long id) {
    State state = graph.roles().get(id);
    if (state == null) {
      throw new ManagementFailure(NOT_FOUND, "角色不存在。");
    }
    return state;
  }

  /** 角色的直接子角色。 */
  public Set<Long> children(long id) {
    Set<Long> children = new TreeSet<>();
    graph.roles().forEach((roleId, role) -> {
      if (role.parents().contains(id)) {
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
      for (Long permission : graph.roles().get(id).permissions()) {
        Permission entry = graph.permissions().get(permission);
        if (!enabledOnly || entry != null && entry.available()) {
          sources.computeIfAbsent(permission, ignored -> new TreeSet<>()).add(id);
        }
      }
    }
    return sources;
  }

  /** 校验新建角色的候选父角色和菜单依赖。 */
  public void validateNew(State proposed) {
    validateSelection(proposed, Set.of());
    Set<Long> effective = new TreeSet<>(sources(proposed.parents(), true).keySet());
    effective.addAll(proposed.permissions());
    validateMenus(effective, proposed.name());
  }

  /** 对更新后的图校验环路与所有后代的菜单依赖。 */
  public void validateUpdate(State proposed) {
    State old = editable(proposed.id());
    validateSelection(proposed, old.permissions());
    if (ancestors(proposed.parents(), false).contains(proposed.id())) {
      throw new ManagementFailure(INVALID_REQUEST, "不能继承自身或形成循环继承。");
    }
    Map<Long, State> roles = new HashMap<>(graph.roles());
    roles.put(proposed.id(), proposed);
    RoleHierarchy updated = new RoleHierarchy(new Snapshot(roles, graph.permissions()));
    for (long id : descendants(proposed.id())) {
      updated.validateMenus(updated.sources(List.of(id), true).keySet(), updated.require(id).name());
    }
  }

  /** 系统预置角色只读。 */
  public State editable(long id) {
    State role = graph.roles().get(id);
    if (role == null) {
      throw new ManagementFailure(NOT_FOUND, "业务角色不存在。");
    }
    if (!BUSINESS.equals(role.type())) {
      throw new ManagementFailure(FORBIDDEN, "预置管理角色只读，不能修改或删除。");
    }
    return role;
  }

  /** 拒绝删除仍有用户、继承或约束关联的角色。 */
  public void validateRemoval(State role, long users, boolean constrained) {
    if (users > 0) {
      throw new ManagementFailure(CONFLICT, "该角色仍关联 " + users + " 个用户，请先撤销用户关联。");
    }
    if (!role.parents().isEmpty() || !children(role.id()).isEmpty()) {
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
        .filter(role -> !enabledOnly || ACTIVE.equals(role.status()))
        .flatMap(role -> role.parents().stream()).toList();
    return ancestors(parents, enabledOnly);
  }

  /** 提供账号默认授权所需的权限目录。 */
  public Collection<Permission> permissions() {
    return graph.permissions().values();
  }

  private void validateSelection(State state, Set<Long> existing) {
    if (!graph.permissions().keySet().containsAll(state.permissions())) {
      throw new ManagementFailure(INVALID_REQUEST, "选择的权限不存在。");
    }
    for (long parent : state.parents()) {
      State role = graph.roles().get(parent);
      if (role == null || !BUSINESS.equals(role.type())) {
        throw new ManagementFailure(INVALID_REQUEST, "父角色必须是当前存在的业务角色。");
      }
    }
    Set<Long> inherited = sources(state.parents(), true).keySet();
    for (long id : state.permissions()) {
      if (!existing.contains(id) && inherited.contains(id)) {
        throw new ManagementFailure(INVALID_REQUEST,
            "权限「" + permission(id).name() + "」已通过继承获得，不能新增重复直接配置。");
      }
    }
  }

  private void validateMenus(Set<Long> ids, String roleName) {
    for (long id : ids) {
      Permission permission = permission(id);
      if (permission.parentId() != null && !ids.contains(permission.parentId())) {
        throw new ManagementFailure(INVALID_REQUEST, "角色「" + roleName + "」的按钮「" + permission.name()
            + "」缺少所属菜单「" + permission(permission.parentId()).name() + "」。");
      }
    }
  }

  /** 由直接角色出发查询配置或生效的继承链。 */
  public Set<Long> ancestors(Collection<Long> ids, boolean enabledOnly) {
    Set<Long> visited = new TreeSet<>();
    ArrayDeque<Long> pending = new ArrayDeque<>(ids);
    while (!pending.isEmpty()) {
      long id = pending.removeFirst();
      State role = graph.roles().get(id);
      if ((!enabledOnly || ACTIVE.equals(role.status())) && visited.add(id)) {
        pending.addAll(role.parents());
      }
    }
    return visited;
  }
}
