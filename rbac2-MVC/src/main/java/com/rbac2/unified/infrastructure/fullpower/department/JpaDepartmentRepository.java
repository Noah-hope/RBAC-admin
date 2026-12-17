package com.rbac2.unified.infrastructure.fullpower.department;

import com.rbac2.unified.infrastructure.persistence.entity.DepartmentEntity;
import com.rbac2.unified.service.fullpower.domain.model.Department;
import com.rbac2.unified.service.fullpower.domain.repository.DepartmentRepository;
import com.rbac2.unified.service.fullpower.domain.repository.UserRepository;
import com.rbac2.unified.service.port.error.BusinessException;
import java.util.List;
import java.util.Optional;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Repository;
import org.springframework.transaction.annotation.Transactional;

/** 部门聚合与共享数据表之间的转换。 */
@Repository("fullpowerDepartmentRepository")
@RequiredArgsConstructor
public class JpaDepartmentRepository implements DepartmentRepository {
  private final com.rbac2.unified.infrastructure.persistence.repository.DepartmentRepository rows;
  private final com.rbac2.unified.infrastructure.persistence.repository.UserRepository user;

  @Override
  public Optional<Department> findById(Long id) {
    return rows.findById(id).map(this::restore);
  }

  @Override
  public List<Department> findAll() {
    return rows.findAll().stream().map(this::restore).toList();
  }

  @Override
  public boolean hasUsers(Long departmentId) {
    return user.existsByDepartmentId(departmentId);
  }

  private Department restore(DepartmentEntity row) {
    return Department.restore(
        row.getId(),
        row.getName(),
        row.getParentId());
  }

  @Override
  @Transactional
  public Department save(Department value) {
    DepartmentEntity row = value.getId() == null ? new DepartmentEntity() : rows.findById(value.getId())
        .orElseThrow(() -> BusinessException.notFound("部门不存在"));
    row.setName(value.getName());
    row.setParentId(value.getParentId());
    rows.save(row);
    return restore(row);
  }

  @Override
  @Transactional
  public void delete(Department value) {
    rows.deleteById(value.getId());
  }
}
