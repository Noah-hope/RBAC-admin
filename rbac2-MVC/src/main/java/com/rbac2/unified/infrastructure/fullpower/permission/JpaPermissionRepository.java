package com.rbac2.unified.infrastructure.fullpower.permission;

import com.rbac2.unified.infrastructure.persistence.entity.PermissionEntity;
import com.rbac2.unified.infrastructure.persistence.repository.ApiPermissionRepository;
import com.rbac2.unified.infrastructure.persistence.repository.RolePermissionRepository;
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
public class JpaPermissionRepository implements PermissionRepository {
  private final com.rbac2.unified.infrastructure.persistence.repository.PermissionRepository rows;
  private final RolePermissionRepository rolePermission;
  private final ApiPermissionRepository apiPermission;

  @Override
  public Optional<Permission> findById(Long id) {
    return rows.findById(id).map(this::restore);
  }

  @Override
  public List<Permission> findAll() {
    return rows.findAll().stream().map(this::restore).toList();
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
    return rows.existsByParentId(id);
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
    PermissionEntity row = value.getId() == null ? new PermissionEntity() : rows.findById(value.getId())
        .orElseThrow(() -> BusinessException.notFound("权限不存在"));
    row.setApplicationId(value.getApplicationId());
    row.setParentId(value.getParentId());
    row.setName(value.getName());
    row.setCode(value.getCode());
    row.setType(value.getType());
    row.setStatus(value.getStatus());
    rows.save(row);
    return restore(row);
  }

  @Override
  @Transactional
  public void delete(Permission value) {
    rows.deleteById(value.getId());
  }
}
