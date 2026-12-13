package com.rbac2.unified.service.structured.department;

import static com.rbac2.unified.service.shared.ManagementFailure.Reason.FORBIDDEN;
import static com.rbac2.unified.service.shared.ManagementFailure.Reason.INVALID_REQUEST;
import static com.rbac2.unified.service.shared.ManagementFailure.Reason.NOT_FOUND;
import static com.rbac2.unified.service.shared.ManagementFailure.Reason.OUTSIDE_MANAGEMENT_SCOPE;

import cn.edu.xmu.clonefactory.util.CloneFactory;
import com.rbac2.unified.infrastructure.persistence.entity.Department;
import com.rbac2.unified.infrastructure.persistence.entity.OperationLogTarget;
import com.rbac2.unified.infrastructure.persistence.mapper.DepartmentMapper;
import com.rbac2.unified.service.port.audit.gateway.OperationLogWriter.Target;
import com.rbac2.unified.service.port.audit.gateway.OperationLogWriter;
import com.rbac2.unified.service.port.department.DepartmentUseCase;
import com.rbac2.unified.service.port.department.command.CreateDepartmentCommand;
import com.rbac2.unified.service.port.department.command.UpdateDepartmentCommand;
import com.rbac2.unified.service.port.department.result.DepartmentNodeResult;
import com.rbac2.unified.service.port.department.result.DepartmentResult;
import com.rbac2.unified.service.port.department.result.DepartmentTreeResult;
import com.rbac2.unified.service.shared.ManagementFailure;
import com.rbac2.unified.service.shared.SessionUser;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.function.Function;
import java.util.stream.Collectors;
import lombok.RequiredArgsConstructor;
import org.springframework.context.annotation.Profile;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * 部门管理与管理范围判断。
 *
 * <p>总管理员管理全部部门；部门管理员只能管理本部门及其下级部门。管理身份的判断也集中在这里，
 * 供其他 Service 复用。
 */
@Service
@Profile("structured")
@RequiredArgsConstructor
public class StructuredDepartmentService implements DepartmentUseCase {

  private final DepartmentMapper departments;

  private final OperationLogWriter operationLogs;

  /**
   * 查询操作人可见的部门树：总管理员从顶层部门开始，部门管理员从本部门开始。
   *
   * @param actor 当前操作人，必须是管理员
   * @return 部门树
   */
  @Transactional(readOnly = true)
  @Override
  public DepartmentTreeResult listTree(SessionUser actor) {
    List<Department> visible = managedDepartments(actor, null);
    Map<Long, List<Department>> children = groupChildren(visible);
    List<Department> roots =
        actor.totalAdmin() ? children.getOrDefault(null, List.of()) : List.of(visible.getFirst());
    return new DepartmentTreeResult(
        roots.stream().map(department -> node(department, children)).toList());
  }

  /**
   * 求操作人可管理的部门子树。
   *
   * <p>未选择部门时返回操作人的全部管理范围；选择了部门时，校验它在管理范围内，再返回以它为根的子树。
   * 结果按广度优先排列，第一个元素就是子树的根。
   *
   * @param actor 当前操作人，必须是管理员
   * @param selectedId 选择的部门 ID，可为 {@code null}
   * @return 可管理的部门，第一个为子树根
   * @throws ManagementFailure 部门不存在为 NOT_FOUND，部门管理员没有所属部门为 FORBIDDEN，
   *     超出管理范围为 OUTSIDE_MANAGEMENT_SCOPE
   */
  public List<Department> managedDepartments(SessionUser actor, Long selectedId) {
    actor.requireAdministrator();
    List<Department> all = departments.findAllByOrderByIdAsc();
    boolean totalAdmin = actor.totalAdmin();
    if (totalAdmin && selectedId == null) {
      return all;
    }

    Map<Long, Department> byId =
        all.stream().collect(Collectors.toMap(department -> department.getId(), Function.identity()));
    Department root = byId.get(totalAdmin ? selectedId : actor.departmentId());
    Department selected = selectedId == null ? root : byId.get(selectedId);
    if (selectedId != null && selected == null) {
      throw new ManagementFailure(NOT_FOUND, "部门不存在。");
    }
    if (root == null) {
      throw new ManagementFailure(FORBIDDEN, "当前部门管理员没有所属部门。");
    }
    Department ancestor = selected;
    while (ancestor != null && !ancestor.getId().equals(root.getId())) {
      ancestor = byId.get(ancestor.getParentId());
    }
    if (ancestor == null) {
      throw new ManagementFailure(OUTSIDE_MANAGEMENT_SCOPE, "请选择本部门或下级部门内的对象。");
    }

    Map<Long, List<Department>> children = groupChildren(all);
    List<Department> visible = new ArrayList<>();
    ArrayDeque<Department> pending = new ArrayDeque<>();
    pending.add(selected);
    while (!pending.isEmpty()) {
      Department department = pending.removeFirst();
      visible.add(department);
      pending.addAll(children.getOrDefault(department.getId(), List.of()));
    }
    return visible;
  }

  /**
   * 查找操作人可管理的部门。
   *
   * @param actor 当前操作人
   * @param id 部门 ID
   * @return 部门
   * @throws ManagementFailure 部门不存在或超出管理范围
   */
  public Department requireManagedDepartment(SessionUser actor, long id) {
    return actor.totalAdmin() ? requireDepartment(id) : managedDepartments(actor, id).getFirst();
  }

  /**
   * 新增部门。
   *
   * @param actor 当前操作人，必须是总管理员
   * @param request 部门名称和可选的上级部门
   * @return 新增的部门
   * @throws ManagementFailure 上级部门不存在时为 NOT_FOUND
   */
  @Transactional
  @Override
  public DepartmentResult create(SessionUser actor, CreateDepartmentCommand request) {
    actor.requireTotalAdmin();
    Department parent =
        request.getParentId() == null ? null : requireDepartment(request.getParentId());

    Department department = CloneFactory.copy(new Department(), request);
    departments.save(department);
    operationLogs.recordGlobal(
        actor,
        "新增部门",
        "上级为" + parentName(parent),
        new Target(OperationLogTarget.DEPARTMENT, department.getId(), department.getName()));
    return new DepartmentResult(department.getId(), department.getName(), department.getParentId());
  }

  /**
   * 修改部门名称或上级部门；上级部门显式传 {@code null} 表示移到顶层。
   *
   * <p>新的上级不能是本部门或其下级部门，否则会形成环。只有实际变化的项写入操作记录。
   *
   * @param actor 当前操作人，必须是总管理员
   * @param id 部门 ID
   * @param request 要修改的字段，至少一项
   * @return 修改后的部门
   * @throws ManagementFailure 部门或上级部门不存在为 NOT_FOUND，没有任何字段或形成环为 INVALID_REQUEST
   */
  @Transactional
  @Override
  public DepartmentResult update(SessionUser actor, long id, UpdateDepartmentCommand request) {
    actor.requireTotalAdmin();
    if (request.getName() == null && !request.isParentProvided()) {
      throw new ManagementFailure(INVALID_REQUEST, "请填写部门名称或上级部门。");
    }

    Department department = requireDepartment(id);
    List<String> changes = new ArrayList<>();
    if (request.getName() != null && !request.getName().equals(department.getName())) {
      changes.add("名称从「" + department.getName() + "」改为「" + request.getName() + "」");
      department.setName(request.getName());
    }
    if (request.isParentProvided()
        && !Objects.equals(request.getParentId(), department.getParentId())) {
      Map<Long, Department> byId =
          departments.findAllByOrderByIdAsc().stream()
              .collect(Collectors.toMap(item -> item.getId(), Function.identity()));
      Department parent = byId.get(request.getParentId());
      if (request.getParentId() != null && parent == null) {
        throw new ManagementFailure(NOT_FOUND, "上级部门不存在。");
      }
      for (Department ancestor = parent;
          ancestor != null;
          ancestor = byId.get(ancestor.getParentId())) {
        if (ancestor.getId().equals(department.getId())) {
          throw new ManagementFailure(INVALID_REQUEST, "上级部门不能是本部门或其下级部门。");
        }
      }
      changes.add(
          "上级从" + parentName(byId.get(department.getParentId())) + "改为" + parentName(parent));
      department.setParentId(request.getParentId());
    }

    if (!changes.isEmpty()) {
      operationLogs.recordGlobal(
          actor,
          "修改部门",
          String.join("，", changes),
          new Target(OperationLogTarget.DEPARTMENT, department.getId(), department.getName()));
    }
    return new DepartmentResult(department.getId(), department.getName(), department.getParentId());
  }

  /** 按 ID 查找部门，不存在时抛出 NOT_FOUND。 */
  private Department requireDepartment(long id) {
    return departments
        .findById(id)
        .orElseThrow(() -> new ManagementFailure(NOT_FOUND, "部门不存在。"));
  }

  /** 按上级部门 ID 分组；顶层部门的键为 {@code null}。 */
  private static Map<Long, List<Department>> groupChildren(List<Department> departments) {
    Map<Long, List<Department>> children = new HashMap<>();
    for (Department department : departments) {
      children.computeIfAbsent(department.getParentId(), key -> new ArrayList<>()).add(department);
    }
    return children;
  }

  /** 递归组装部门树节点。 */
  private static DepartmentNodeResult node(Department department, Map<Long, List<Department>> children) {
    List<DepartmentNodeResult> descendants =
        children.getOrDefault(department.getId(), List.of()).stream()
            .map(child -> node(child, children))
            .toList();
    return new DepartmentNodeResult(
        department.getId(), department.getName(), department.getParentId(), descendants);
  }

  /** 操作记录中显示的上级部门名称，顶层部门显示为「顶层」。 */
  private static String parentName(Department department) {
    return department == null ? "顶层" : "「" + department.getName() + "」";
  }
}
