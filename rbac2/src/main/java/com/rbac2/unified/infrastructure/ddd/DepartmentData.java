package com.rbac2.unified.infrastructure.ddd;

import com.rbac2.unified.infrastructure.persistence.mapper.DepartmentMapper;
import com.rbac2.unified.service.ddd.domain.department.Department;
import com.rbac2.unified.service.ddd.domain.department.DepartmentRepository;
import com.rbac2.unified.service.ddd.domain.department.DepartmentTree;
import java.util.Optional;
import lombok.RequiredArgsConstructor;
import org.springframework.context.annotation.Profile;
import org.springframework.stereotype.Component;

/** 部门仓储的 JPA 实现：一个部门聚合对应 sys_department 的一行。 */
@Component
@Profile("ddd")
@RequiredArgsConstructor
public class DepartmentData implements DepartmentRepository {
  private final DepartmentMapper departments;

  /** 按 ID 读取部门。 */
  public Optional<Department> findById(long id) {
    return departments.findById(id).map(DepartmentData::toDomain);
  }

  /** 一次读取全部部门构建部门树。 */
  public DepartmentTree loadTree() {
    return new DepartmentTree(
        departments.findAll().stream().map(DepartmentData::toDomain).toList());
  }

  /** 把部门映射到持久化对象后保存；新部门回填数据库生成的 ID。 */
  public void save(Department department) {
    com.rbac2.unified.infrastructure.persistence.entity.Department po =
        department.getId() == null
            ? new com.rbac2.unified.infrastructure.persistence.entity.Department()
            : departments.findById(department.getId()).orElseThrow();
    po.setParentId(department.getParentId());
    po.setName(department.getName());
    com.rbac2.unified.infrastructure.persistence.entity.Department saved = departments.save(po);
    if (department.getId() == null) {
      department.assignId(saved.getId());
    }
  }

  /** 持久化对象 → 部门聚合。 */
  private static Department toDomain(com.rbac2.unified.infrastructure.persistence.entity.Department po) {
    return new Department(po.getId(), po.getName(), po.getParentId());
  }
}
