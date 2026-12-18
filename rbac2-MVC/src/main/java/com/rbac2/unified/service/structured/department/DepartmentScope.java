package com.rbac2.unified.service.structured.department;

import com.rbac2.unified.infrastructure.persistence.entity.DepartmentEntity;
import com.rbac2.unified.infrastructure.persistence.repository.DepartmentJpaRepository;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import lombok.RequiredArgsConstructor;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;

/** 用户管理和约束持有人明细共用部门可见范围。 */
@Component
@RequiredArgsConstructor
@ConditionalOnProperty(name = "app.backend-strategy", havingValue = "structured", matchIfMissing = true)
public class DepartmentScope {
  private final DepartmentJpaRepository departmentRepository;

  public Set<Long> subtree(Long root) {
    Map<Long, List<Long>> children = new HashMap<>();
    for (DepartmentEntity department : departmentRepository.findAll()) {
      children.computeIfAbsent(department.getParentId(), key -> new ArrayList<>()).add(department.getId());
    }
    Set<Long> scope = new HashSet<>();
    ArrayDeque<Long> pending = new ArrayDeque<>();
    pending.add(root);
    while (!pending.isEmpty()) {
      Long id = pending.removeFirst();
      if (scope.add(id)) {
        pending.addAll(children.getOrDefault(id, List.of()));
      }
    }
    return scope;
  }
}
