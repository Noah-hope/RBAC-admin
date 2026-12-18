package com.rbac2.unified.infrastructure.persistence.adapter.fullpower;

import com.rbac2.unified.infrastructure.persistence.entity.PermissionEntity;
import com.rbac2.unified.infrastructure.persistence.repository.ApiPermissionJpaRepository;
import com.rbac2.unified.infrastructure.persistence.repository.PermissionJpaRepository;
import com.rbac2.unified.infrastructure.persistence.repository.RolePermissionJpaRepository;
import com.rbac2.unified.service.fullpower.domain.model.Permission;
import com.rbac2.unified.service.fullpower.domain.repository.PermissionRepository;
import com.rbac2.unified.service.port.error.BusinessException;
import java.util.List;
import java.util.Optional;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Repository;
import org.springframework.transaction.annotation.Transactional;

/** 权限聚合与共享数据表之间的转换。 */
@Repository("fullpowerPermissionRepository")
@RequiredArgsConstructor
public class JpaPermissionRepositoryAdapter implements PermissionRepository {
  private final PermissionJpaRepository permission;
  private final RolePermissionJpaRepository rolePermission;
  private final ApiPermissionJpaRepository apiPermission;

  @Override
  public Optional<Permission> findById(Long id) {
    return permission.findById(id).map(this::restore);
  }

  @Override
  public List<Permission> findAll() {
    return permission.findAll().stream().map(this::restore).toList();
  }

  @Override
  public List<Permission> findByApplicationId(Long applicationId) {
    return permission.findByApplicationId(applicationId).stream().map(this::restore).toList();
  }

  @Override
  public Optional<Permission> findByApplicationIdAndCode(Long applicationId, String code) {
    return permission.findByApplicationIdAndCode(applicationId, code).map(this::restore);
  }

  @Override
  public boolean hasRoles(Long id) {
    return rolePermission.existsByPermissionId(id);
  }

  @Override
  public boolean hasApis(Long id) {
    return apiPermission.existsByPermissionId(id);
  }

  @Override
  public boolean hasButtons(Long id) {
    return permission.existsByParentId(id);
  }

  private Permission restore(PermissionEntity row) {
    return Permission.restore(
        row.getId(),
        row.getApplicationId(),
        row.getParentId(),
        row.getName(),
        row.getCode(),
        row.getType(),
        row.getStatus());
  }

  @Override
  @Transactional
  public Permission save(Permission value) {
    PermissionEntity row;
    if (value.getId() == null) {
      row = new PermissionEntity();
      row.setApplicationId(value.getApplicationId());
    } else {
      row = permission.findById(value.getId())
          .orElseThrow(() -> BusinessException.notFound("权限不存在"));
    }
    row.setParentId(value.getParentId());
    row.setName(value.getName());
    row.setCode(value.getCode());
    row.setType(value.getType());
    row.setStatus(value.getStatus());
    permission.save(row);
    return restore(row);
  }

  @Override
  @Transactional
  public void delete(Permission value) {
    permission.deleteById(value.getId());
  }
}
