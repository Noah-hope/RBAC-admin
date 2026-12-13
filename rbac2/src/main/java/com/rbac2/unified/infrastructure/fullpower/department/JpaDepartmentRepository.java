package com.rbac2.unified.infrastructure.fullpower.department;

import com.rbac2.unified.infrastructure.persistence.mapper.DepartmentMapper;
import com.rbac2.unified.service.fullpower.domain.model.Department;
import com.rbac2.unified.service.fullpower.domain.repository.DepartmentRepository;
import java.util.List;
import java.util.Optional;
import lombok.RequiredArgsConstructor;
import org.springframework.context.annotation.Profile;
import org.springframework.stereotype.Repository;

/** 通过共享 JPA 部门表读写组织快照。 */
@Repository
@Profile("fullpower")
@RequiredArgsConstructor
public class JpaDepartmentRepository implements DepartmentRepository {
  private final DepartmentMapper departments;

  /** 查找部门状态。 */
  @Override
  public Optional<Department> find(long id) {
    return departments.findById(id).map(this::toDomain);
  }

  /** 批量加载按 ID 排列的部门。 */
  @Override
  public List<Department> findAll() {
    return departments.findAllByOrderByIdAsc().stream().map(this::toDomain).toList();
  }

  /** 新增部门时返回数据库生成的主键。 */
  @Override
  public Department save(Department state) {
    com.rbac2.unified.infrastructure.persistence.entity.Department row = state.id() == null
        ? new com.rbac2.unified.infrastructure.persistence.entity.Department()
        : departments.findById(state.id()).orElseThrow();
    row.setName(state.name());
    row.setParentId(state.parentId());
    return toDomain(departments.save(row));
  }

  private Department toDomain(com.rbac2.unified.infrastructure.persistence.entity.Department row) {
    return Department.restore(row.getId(), row.getName(), row.getParentId(), null);
  }
}
