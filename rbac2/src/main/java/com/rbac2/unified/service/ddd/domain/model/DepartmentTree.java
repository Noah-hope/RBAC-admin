package com.rbac2.unified.service.ddd.domain.model;

import static com.rbac2.unified.service.shared.ManagementFailure.Reason.INVALID_REQUEST;
import static com.rbac2.unified.service.shared.ManagementFailure.Reason.NOT_FOUND;

import com.rbac2.unified.service.shared.ManagementFailure;
import com.rbac2.unified.service.shared.SessionUser;
import java.util.ArrayDeque;
import java.util.Collection;
import java.util.Collections;
import java.util.HashMap;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.TreeMap;
import java.util.TreeSet;

/**
 * 部门树：全部部门及其上下级关系的只读快照（领域服务）。
 *
 * <p>构造时把"部门 → 上级"反转为"部门 → 直接下级"，之后只做只读查询：判断部门管理员的管理范围、
 * 组装部门树视图、检查移动部门时是否会形成循环。快照中的部门对象只用于读取名称和上级，
 * 修改部门请通过仓储读取部门聚合。
 */
public final class DepartmentTree {
  private final Map<Long, Department> departments;
  private final Map<Long, Set<Long>> children;
  private final Set<Long> roots;

  /**
   * 根据全部部门构造部门树。
   *
   * @param departments 全部部门，顶级部门的上级为 null
   */
  public DepartmentTree(Collection<Department> departments) {
    TreeMap<Long, Department> byId = new TreeMap<>();
    HashMap<Long, Set<Long>> reversed = new HashMap<>();
    TreeSet<Long> topLevel = new TreeSet<>();
    for (Department department : departments) {
      byId.put(department.getId(), department);
      if (department.getParentId() == null) {
        topLevel.add(department.getId());
      } else {
        reversed.computeIfAbsent(department.getParentId(), key -> new TreeSet<>()).add(department.getId());
      }
    }
    this.departments = Collections.unmodifiableMap(byId);
    this.children = Map.copyOf(reversed);
    this.roots = Collections.unmodifiableSet(topLevel);
  }

  /**
   * 判断部门是否存在。
   *
   * @param departmentId 部门 ID
   * @return 部门在树中时为 true
   */
  public boolean contains(long departmentId) {
    return departments.containsKey(departmentId);
  }

  /**
   * 按 ID 查找部门快照。
   *
   * @param departmentId 部门 ID
   * @return 部门不存在时为空
   */
  public Optional<Department> find(long departmentId) {
    return Optional.ofNullable(departments.get(departmentId));
  }

  /**
   * 全部部门 ID，即总管理员可以管理的组织范围。
   *
   * @return 按 ID 升序排列的部门 ID
   */
  public Set<Long> allIds() {
    return departments.keySet();
  }

  /**
   * 顶级部门（没有上级的部门）。
   *
   * @return 按 ID 升序排列的部门 ID
   */
  public Set<Long> rootIds() {
    return roots;
  }

  /**
   * 部门的直接下级。
   *
   * @param departmentId 部门 ID
   * @return 按 ID 升序排列的直接下级部门 ID，没有下级时为空
   */
  public Set<Long> childrenOf(long departmentId) {
    return Collections.unmodifiableSet(children.getOrDefault(departmentId, Set.of()));
  }

  /**
   * 部门自身及全部下级部门（多层），即部门管理员可以管理的组织范围。
   *
   * <p>按广度优先遍历，已访问的部门不再展开，避免脏数据形成环时死循环。
   *
   * @param rootId 起始部门 ID
   * @return 按 ID 升序排列的部门 ID 集合，包含起始部门
   */
  public Set<Long> subtreeOf(long rootId) {
    TreeSet<Long> visited = new TreeSet<>();
    ArrayDeque<Long> pending = new ArrayDeque<>();
    pending.add(rootId);
    while (!pending.isEmpty()) {
      Long id = pending.removeFirst();
      if (visited.add(id)) pending.addAll(children.getOrDefault(id, Set.of()));
    }
    return visited;
  }

  /**
   * 检查部门能否移动到新的上级下：上级必须存在，且不能是本部门或其下级部门，否则会形成循环。
   *
   * @param departmentId 要移动的部门 ID
   * @param newParentId 新的上级部门 ID，null 表示改为顶级部门（总是允许）
   * @throws ManagementFailure 上级不存在时为 NOT_FOUND，形成循环时为 INVALID_REQUEST
   */
  public void ensureCanMove(long departmentId, Long newParentId) {
    if (newParentId == null) return;
    if (!contains(newParentId)) throw new ManagementFailure(NOT_FOUND, "上级部门不存在。");
    if (subtreeOf(departmentId).contains(newParentId))
      throw new ManagementFailure(INVALID_REQUEST, "上级部门不能是本部门或其下级部门。");
  }

  /** 总管理员可访问全部部门，部门管理员从其所属部门向下管理。 */
  public Set<Long> scopeOf(SessionUser actor) {
    return manageableDepartments(actor, null);
  }

  /** 先校验选中部门是否存在，再判断其是否属于管理范围。 */
  public Set<Long> manageableDepartments(SessionUser actor, Long selectedId) {
    actor.requireAdministrator();
    if (selectedId != null && !contains(selectedId)) {
      throw new ManagementFailure(NOT_FOUND, "部门不存在。");
    }
    if (actor.totalAdmin()) {
      return selectedId == null ? allIds() : subtreeOf(selectedId);
    }
    if (actor.departmentId() == null || !contains(actor.departmentId())) {
      throw new ManagementFailure(ManagementFailure.Reason.FORBIDDEN, "当前部门管理员没有所属部门。");
    }
    Set<Long> scope = subtreeOf(actor.departmentId());
    if (selectedId == null) return scope;
    if (!scope.contains(selectedId)) {
      throw new ManagementFailure(ManagementFailure.Reason.OUTSIDE_MANAGEMENT_SCOPE,
          "请选择本部门或下级部门内的对象。");
    }
    return subtreeOf(selectedId);
  }

  /** 返回管理员有权操作的部门。 */
  public Department requireManagedDepartment(SessionUser actor, long departmentId) {
    manageableDepartments(actor, departmentId);
    return departments.get(departmentId);
  }

  /** 批量授权要求全部用户都在管理范围内，总管理员可操作无所属部门的用户。 */
  public void ensureCovers(SessionUser actor, Collection<User> users) {
    if (actor.totalAdmin()) return;
    Set<Long> scope = scopeOf(actor);
    if (users.stream().anyMatch(user -> user.getDepartmentId() == null || !scope.contains(user.getDepartmentId()))) {
      throw new ManagementFailure(ManagementFailure.Reason.OUTSIDE_MANAGEMENT_SCOPE,
          "请选择本部门或下级部门内的用户。");
    }
  }

  /** 调动用户和任免部门管理员使用专门的拒绝提示。 */
  public static void requireOrganizationAuthority(SessionUser actor) {
    if (!actor.totalAdmin()) {
      throw new ManagementFailure(ManagementFailure.Reason.FORBIDDEN, "只有总管理员可以调动用户或任免部门管理员。");
    }
  }
}
