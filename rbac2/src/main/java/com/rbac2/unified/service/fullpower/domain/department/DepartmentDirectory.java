package com.rbac2.unified.service.fullpower.domain.department;

import com.rbac2.unified.service.fullpower.domain.department.DepartmentRepository.Department;
import com.rbac2.unified.service.shared.ManagementFailure;
import com.rbac2.unified.service.shared.SessionUser;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import lombok.RequiredArgsConstructor;
import static com.rbac2.unified.service.shared.ManagementFailure.Reason.FORBIDDEN;
import static com.rbac2.unified.service.shared.ManagementFailure.Reason.INVALID_REQUEST;
import static com.rbac2.unified.service.shared.ManagementFailure.Reason.NOT_FOUND;
import static com.rbac2.unified.service.shared.ManagementFailure.Reason.OUTSIDE_MANAGEMENT_SCOPE;

/** 组织目录维护部门关系、管理范围以及变更后的部门状态。 */
@RequiredArgsConstructor
public final class DepartmentDirectory {
  private final DepartmentRepository departments;

  /** 查询组织树的节点及直属下级。 */
  public record Node(Department department, List<Node> children) {}

  /** 部门变更及用于审计的实际变化。 */
  public record Change(Department department, String detail) {}

  /** 返回总管理员或部门管理员可见的树。 */
  public List<Node> tree(SessionUser actor) {
    requireAdministrator(actor);
    List<Department> all = departments.findAll();
    Map<Long, List<Department>> children = children(all);
    List<Department> roots = isTotalAdmin(actor) ? children.getOrDefault(null, List.of())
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
    requireAdministrator(actor);
    List<Department> all = departments.findAll();
    if (selectedId == null && isTotalAdmin(actor)) {
      return all;
    }
    Department selected = selectedId == null ? requireManagedRoot(actor, all)
        : all.stream().filter(department -> department.id().equals(selectedId)).findFirst()
            .orElseThrow(() -> new ManagementFailure(NOT_FOUND, "部门不存在。"));
    Map<Long, List<Department>> children = children(all);
    if (!isTotalAdmin(actor)) {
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

  /** 确保调用者可以使用组织管理入口。 */
  public static void requireAdministrator(SessionUser actor) {
    if (!"TOTAL_ADMIN".equals(actor.managementRole()) && !"DEPARTMENT_ADMIN".equals(actor.managementRole())) {
      throw new ManagementFailure(FORBIDDEN, "当前角色无权管理用户和部门。");
    }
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

  /** 总管理员在指定上级下新建部门。 */
  public Change create(SessionUser actor, String name, Long parentId) {
    requireTotalAdmin(actor);
    Department parent = parentId == null ? null : requireDepartment(parentId);
    Department saved = departments.save(new Department(null, name, parentId));
    return new Change(saved, "上级为" + label(parent));
  }

  /** 在整次修改一起提交前检查新上级，防止形成循环。 */
  public Change update(SessionUser actor, long id, String name, boolean parentProvided, Long parentId) {
    requireTotalAdmin(actor);
    if (name == null && !parentProvided) {
      throw new ManagementFailure(INVALID_REQUEST, "请填写部门名称或上级部门。");
    }
    Department before = requireDepartment(id);
    String nextName = name == null ? before.name() : name;
    Long nextParent = parentProvided ? parentId : before.parentId();
    List<String> changes = new ArrayList<>();
    if (!nextName.equals(before.name())) {
      changes.add("名称从「" + before.name() + "」改为「" + nextName + "」");
    }
    if (!Objects.equals(nextParent, before.parentId())) {
      Department target = parent(nextParent);
      requireAcyclic(before.id(), target);
      changes.add("上级从" + label(parent(before.parentId())) + "改为" + label(target));
    }
    return changes.isEmpty() ? new Change(before, null)
        : new Change(departments.save(new Department(id, nextName, nextParent)), String.join("，", changes));
  }

  private Department requireDepartment(long id) {
    return departments.find(id).orElseThrow(() -> new ManagementFailure(NOT_FOUND, "部门不存在。"));
  }

  private Department parent(Long id) {
    return id == null ? null : departments.find(id)
        .orElseThrow(() -> new ManagementFailure(NOT_FOUND, "上级部门不存在。"));
  }

  private void requireAcyclic(long moving, Department parent) {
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

  private String label(Department department) {
    return department == null ? "顶层" : "「" + department.name() + "」";
  }

  private boolean isTotalAdmin(SessionUser actor) {
    return "TOTAL_ADMIN".equals(actor.managementRole());
  }

  private void requireTotalAdmin(SessionUser actor) {
    if (!isTotalAdmin(actor)) {
      throw new ManagementFailure(FORBIDDEN, "当前操作仅限总管理员。");
    }
  }
}
