package com.rbac2.unified.service.ddd.domain.model;

import com.rbac2.unified.service.port.error.BusinessException;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/** 【GRASP 13.5 高内聚】部门树用同一份组织快照判断上下级关系、展开子树并检查迁移是否成环。部门调整后重建快照。 */
public final class DepartmentTree {

  private final Map<Long, Department> departments = new HashMap<>();
  private final Map<Long, List<Long>> children = new HashMap<>();

  /** 按直属上级建立索引；所有节点必须能从唯一根部门到达。 */
  public DepartmentTree(List<Department> nodes) {
    Long rootId = null;
    for (Department node : nodes) {
      Long id = node.getId();
      if (id == null || departments.putIfAbsent(id, copy(node)) != null) {
        throw BusinessException.conflict("部门标识缺失或重复");
      }
      if (node.isRoot()) {
        if (rootId != null) {
          throw BusinessException.conflict("只能有一个根部门");
        }
        rootId = id;
      } else {
        children.computeIfAbsent(node.getParentId(), key -> new ArrayList<>()).add(id);
      }
    }
    if (rootId == null || subtreeOf(rootId).size() != departments.size()) {
      throw BusinessException.conflict("部门必须归属同一根节点，不能缺少上级或形成环");
    }
  }

  /** 根据完整部门树判断指定部门是否有直属下级。 */
  public boolean hasChildren(Long id) {
    requireDepartment(id);
    return children.containsKey(id);
  }

  /** 返回直属下级的副本，外部变更不影响当前快照。 */
  public List<Department> childrenOf(Long id) {
    requireDepartment(id);
    return children.getOrDefault(id, List.of()).stream()
        .map(departments::get)
        .map(DepartmentTree::copy)
        .toList();
  }

  /** 包括部门自身和全部下级。 */
  public Set<Long> subtreeOf(Long id) {
    requireDepartment(id);
    Set<Long> result = new HashSet<>();
    ArrayDeque<Long> pending = new ArrayDeque<>();
    pending.add(id);
    while (!pending.isEmpty()) {
      Long current = pending.removeFirst();
      result.add(current);
      pending.addAll(children.getOrDefault(current, List.of()));
    }
    return Set.copyOf(result);
  }

  /** 未指定部门时查询整个管理范围，指定后可选择是否包含该部门的下级。 */
  public Set<Long> userQueryScope(Long managerDepartmentId, Long requestedDepartmentId, boolean includeChildren) {
    if (requestedDepartmentId == null) {
      return subtreeOf(managerDepartmentId);
    }
    if (!covers(managerDepartmentId, requestedDepartmentId)) {
      throw BusinessException.forbidden("超出用户管理范围");
    }
    return includeChildren ? subtreeOf(requestedDepartmentId) : Set.of(requestedDepartmentId);
  }

  /** 根部门只能保留空上级，其他部门不能移动到自身及下级。 */
  public void ensureCanMove(Long id, Long parentId) {
    requireDepartment(id);
    if (departments.get(id).isRoot()) {
      if (parentId != null) {
        throw BusinessException.conflict("根部门不能设置上级");
      }
      return;
    }
    if (parentId == null) {
      throw BusinessException.conflict("非根部门必须指定上级");
    }
    if (covers(id, parentId)) {
      throw BusinessException.conflict("上级不能是部门自身或其下级");
    }
  }

  /** 沿目标部门向上查找，管理范围包含管理者所在部门。 */
  public boolean covers(Long managerDepartmentId, Long targetDepartmentId) {
    requireDepartment(managerDepartmentId);
    requireDepartment(targetDepartmentId);
    for (Long current = targetDepartmentId; current != null; current = departments.get(current).getParentId()) {
      if (current.equals(managerDepartmentId)) {
        return true;
      }
    }
    return false;
  }

  /** 调动用户时，调出与调入部门都必须在管理范围内。 */
  public boolean covers(Long managerDepartmentId, Long sourceDepartmentId, Long destinationDepartmentId) {
    return covers(managerDepartmentId, sourceDepartmentId)
        && covers(managerDepartmentId, destinationDepartmentId);
  }

  void requireDepartment(Long id) {
    if (!departments.containsKey(id)) {
      throw BusinessException.notFound("部门不存在");
    }
  }

  private static Department copy(Department node) {
    return Department.restore(node.getId(), node.getName(), node.getParentId());
  }
}
