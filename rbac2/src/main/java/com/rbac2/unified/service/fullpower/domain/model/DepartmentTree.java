package com.rbac2.unified.service.fullpower.domain.model;

import static com.rbac2.unified.service.shared.ManagementFailure.Reason.FORBIDDEN;
import static com.rbac2.unified.service.shared.ManagementFailure.Reason.INVALID_REQUEST;
import static com.rbac2.unified.service.shared.ManagementFailure.Reason.NOT_FOUND;
import static com.rbac2.unified.service.shared.ManagementFailure.Reason.OUTSIDE_MANAGEMENT_SCOPE;

import com.rbac2.unified.service.fullpower.domain.repository.DepartmentRepository;
import com.rbac2.unified.service.shared.ManagementFailure;
import com.rbac2.unified.service.shared.SessionUser;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import lombok.RequiredArgsConstructor;

/** 组织树维护部门关系、防环和管理范围。 */
@RequiredArgsConstructor
public final class DepartmentTree {
  private final DepartmentRepository departments;

  /** 查询组织树的节点及直属下级。 */
  public record Node(Department department, List<Node> children) {}

  /** 返回总管理员或部门管理员可见的树。 */
  public List<Node> tree(SessionUser actor) {
    actor.requireAdministrator();
    List<Department> all = departments.findAll();
    Map<Long, List<Department>> children = children(all);
    List<Department> roots = actor.totalAdmin() ? children.getOrDefault(null, List.of())
        : List.of(requireManagedRoot(actor, all));
    return roots.stream().map(root -> build(root, children)).toList();
  }

  /** 根据本部门及下级计算可以管理的部门 ID。 */
  public Set<Long> managedDepartmentIds(SessionUser actor) {
    Set<Long> ids = new HashSet<>();
    tree(actor).forEach(root -> collectIds(root, ids));
    return ids;
  }

  /** 查询指定管理子树，首项为所选部门。 */
  public List<Department> scope(SessionUser actor, Long selectedId) {
    actor.requireAdministrator();
    List<Department> all = departments.findAll();
    if (selectedId == null && actor.totalAdmin()) {
      return all;
    }
    Department selected = selectedId == null ? requireManagedRoot(actor, all)
        : all.stream().filter(department -> department.id().equals(selectedId)).findFirst()
            .orElseThrow(() -> new ManagementFailure(NOT_FOUND, "部门不存在。"));
    Map<Long, List<Department>> children = children(all);
    if (!actor.totalAdmin()) {
      Set<Long> managed = new HashSet<>();
      collectIds(build(requireManagedRoot(actor, all), children), managed);
      if (!managed.contains(selected.id())) {
        throw new ManagementFailure(OUTSIDE_MANAGEMENT_SCOPE, "请选择本部门或下级部门内的对象。");
      }
    }
    List<Department> visible = new ArrayList<>();
    collectDepartments(build(selected, children), visible);
    return visible;
  }

  private Map<Long, List<Department>> children(List<Department> all) {
    Map<Long, List<Department>> children = new HashMap<>();
    all.forEach(department -> children.computeIfAbsent(department.parentId(), ignored -> new ArrayList<>())
        .add(department));
    return children;
  }

  private void collectDepartments(Node root, List<Department> visible) {
    visible.add(root.department());
    root.children().forEach(child -> collectDepartments(child, visible));
  }

  Department parent(Long id) {
    return id == null ? null : departments.find(id)
        .orElseThrow(() -> new ManagementFailure(NOT_FOUND, "上级部门不存在。"));
  }

  void requireAcyclic(long moving, Department parent) {
    for (Department candidate = parent; candidate != null; candidate = parent(candidate.parentId())) {
      if (candidate.id() == moving) {
        throw new ManagementFailure(INVALID_REQUEST, "上级部门不能是本部门或其下级部门。");
      }
    }
  }

  private Department requireManagedRoot(SessionUser actor, List<Department> all) {
    return all.stream().filter(department -> department.id().equals(actor.departmentId())).findFirst()
        .orElseThrow(() -> new ManagementFailure(FORBIDDEN, "当前部门管理员没有所属部门。"));
  }

  private Node build(Department root, Map<Long, List<Department>> children) {
    return new Node(root, children.getOrDefault(root.id(), List.of()).stream()
        .map(child -> build(child, children)).toList());
  }

  private void collectIds(Node root, Set<Long> ids) {
    ids.add(root.department().id());
    root.children().forEach(child -> collectIds(child, ids));
  }
}
