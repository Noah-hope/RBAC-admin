package com.rbac2.unified.infrastructure.persistence.adapter.fullpower;

import com.rbac2.unified.infrastructure.persistence.entity.RoleEntity;
import com.rbac2.unified.infrastructure.persistence.entity.RoleInheritanceEntity;
import com.rbac2.unified.infrastructure.persistence.entity.RolePermissionEntity;
import com.rbac2.unified.infrastructure.persistence.repository.RoleInheritanceJpaRepository;
import com.rbac2.unified.infrastructure.persistence.repository.RoleJpaRepository;
import com.rbac2.unified.infrastructure.persistence.repository.RolePermissionJpaRepository;
import com.rbac2.unified.infrastructure.persistence.repository.UserRoleJpaRepository;
import com.rbac2.unified.infrastructure.security.ProtectedData;
import com.rbac2.unified.service.fullpower.domain.model.Role;
import com.rbac2.unified.service.fullpower.domain.repository.RoleRepository;
import com.rbac2.unified.service.port.error.BusinessException;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.stream.Collectors;
import lombok.RequiredArgsConstructor;
import org.hibernate.exception.ConstraintViolationException;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Repository;
import org.springframework.transaction.annotation.Transactional;

/** 角色聚合与共享数据表之间的转换。 */
@Repository("fullpowerRoleRepository")
@RequiredArgsConstructor
public class JpaRoleRepositoryAdapter implements RoleRepository {
  private final RoleJpaRepository role;
  private final RolePermissionJpaRepository rolePermission;
  private final RoleInheritanceJpaRepository roleInheritance;
  private final UserRoleJpaRepository userRole;
  private final ProtectedData protection;

  @Override
  public Optional<Role> findById(Long id) {
    return role.findById(id).map(this::restore);
  }

  @Override
  public Optional<Role> findByName(String name) {
    return role.findByName(name).map(this::restore);
  }

  @Override
  public List<Role> findAll() {
    List<RoleEntity> values = role.findAll();
    if (values.isEmpty()) {
      return List.of();
    }
    List<Long> ids = values.stream().map(RoleEntity::getId).toList();
    Map<Long, Set<Long>> permissionIds = rolePermission.findByRoleIdIn(ids).stream()
        .collect(Collectors.groupingBy(RolePermissionEntity::getRoleId,
            Collectors.mapping(RolePermissionEntity::getPermissionId, Collectors.toSet())));
    Map<Long, Set<Long>> parentIds = roleInheritance.findByRoleIdIn(ids).stream()
        .collect(Collectors.groupingBy(RoleInheritanceEntity::getRoleId,
            Collectors.mapping(RoleInheritanceEntity::getParentRoleId, Collectors.toSet())));
    return values.stream().map(row -> restore(row,
        permissionIds.getOrDefault(row.getId(), Set.of()),
        parentIds.getOrDefault(row.getId(), Set.of()))).toList();
  }

  @Override
  public boolean hasUsers(Long id) {
    return userRole.existsByRoleId(id);
  }

  @Override
  public boolean hasChildren(Long id) {
    return roleInheritance.existsByParentRoleId(id);
  }

  private Role restore(RoleEntity row) {
    return restore(row,
        rolePermission.findByRoleIdIn(List.of(row.getId())).stream()
            .map(RolePermissionEntity::getPermissionId).collect(Collectors.toSet()),
        roleInheritance.findByRoleIdIn(List.of(row.getId())).stream()
            .map(RoleInheritanceEntity::getParentRoleId).collect(Collectors.toSet()));
  }

  private Role restore(RoleEntity row, Set<Long> permissionIds, Set<Long> parentIds) {
    protection.verify(row.getPermissionSetMac(), protection.permissions(row.getId(), permissionIds));
    return Role.restore(
        row.getId(),
        row.getName(),
        row.getDescription(),
        row.getStatus(),
        parentIds,
        permissionIds);
  }

  @Override
  @Transactional
  public Role save(Role value) {
    RoleEntity row = value.getId() == null ? new RoleEntity() : role.findById(value.getId())
        .orElseThrow(() -> BusinessException.notFound("角色不存在"));
    Role previous = value.getId() == null ? null : restore(row);
    row.setName(value.getName());
    row.setDescription(value.getDescription());
    row.setStatus(value.getStatus());
    // 自增标识参与签名，首次插入后在同一事务内完成签名。
    if (previous == null) {
      row.setPermissionSetMac(new byte[32]);
    }
    if (previous == null || !previous.getName().equals(value.getName())) {
      saveRole(row);
    }
    row.setPermissionSetMac(protection.permissions(row.getId(), value.getPermissionIds()));
    syncPermissionIds(row.getId(), previous == null ? Set.of() : previous.getPermissionIds(), value.getPermissionIds());
    syncParentIds(row.getId(), previous == null ? Set.of() : previous.getParentIds(), value.getParentIds());
    return restore(row);
  }

  /** 新增或改名时立即检查名称唯一键，其他完整性错误交给统一异常处理。 */
  private void saveRole(RoleEntity row) {
    try {
      role.saveAndFlush(row);
    } catch (DataIntegrityViolationException error) {
      if (error.getCause() instanceof ConstraintViolationException violation
          && ("uq_role_name".equals(violation.getConstraintName())
              || "sys_role.uq_role_name".equals(violation.getConstraintName()))) {
        throw BusinessException.conflict("角色名称已存在");
      }
      throw error;
    }
  }

  private void syncPermissionIds(Long id, Set<Long> before, Set<Long> after) {
    before.stream().filter(item -> !after.contains(item))
        .forEach(item -> rolePermission.deleteById(new RolePermissionEntity.Key(id, item)));
    after.stream().filter(item -> !before.contains(item))
        .forEach(item -> rolePermission.save(new RolePermissionEntity(id, item)));
  }

  private void syncParentIds(Long id, Set<Long> before, Set<Long> after) {
    before.stream().filter(item -> !after.contains(item))
        .forEach(item -> roleInheritance.deleteById(new RoleInheritanceEntity.Key(id, item)));
    after.stream().filter(item -> !before.contains(item))
        .forEach(item -> roleInheritance.save(new RoleInheritanceEntity(id, item)));
  }

  @Override
  @Transactional
  public void delete(Role value) {
    syncPermissionIds(value.getId(), value.getPermissionIds(), Set.of());
    role.deleteById(value.getId());
  }
}
