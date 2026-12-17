package com.rbac2.unified.infrastructure.persistence.adapter.fullpower;

import com.rbac2.unified.infrastructure.persistence.entity.DepartmentEntity;
import com.rbac2.unified.infrastructure.persistence.repository.DepartmentJpaRepository;
import com.rbac2.unified.infrastructure.persistence.repository.UserJpaRepository;
import com.rbac2.unified.service.fullpower.domain.model.Department;
import com.rbac2.unified.service.fullpower.domain.repository.DepartmentRepository;
import com.rbac2.unified.service.port.error.BusinessException;
import java.util.List;
import java.util.Optional;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Repository;
import org.springframework.transaction.annotation.Transactional;

/** 部门聚合与共享数据表之间的转换。 */
@Repository("fullpowerDepartmentRepository")
@RequiredArgsConstructor
public class JpaDepartmentRepositoryAdapter implements DepartmentRepository {
  private final DepartmentJpaRepository department;
  private final UserJpaRepository user;

  @Override
  public Optional<Department> findById(Long id) {
    return department.findById(id).map(this::restore);
  }

  @Override
  public List<Department> findAll() {
    return department.findAll().stream().map(this::restore).toList();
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
    DepartmentEntity row = value.getId() == null ? new DepartmentEntity() : department.findById(value.getId())
        .orElseThrow(() -> BusinessException.notFound("部门不存在"));
    row.setName(value.getName());
    row.setParentId(value.getParentId());
    department.save(row);
    return restore(row);
  }

  @Override
  @Transactional
  public void delete(Department value) {
    department.deleteById(value.getId());
  }
}
