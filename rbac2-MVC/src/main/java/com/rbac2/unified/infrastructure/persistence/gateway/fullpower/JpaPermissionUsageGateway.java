package com.rbac2.unified.infrastructure.persistence.gateway.fullpower;

import com.rbac2.unified.infrastructure.persistence.repository.ApiPermissionJpaRepository;
import com.rbac2.unified.infrastructure.persistence.repository.ConstraintMemberJpaRepository;
import com.rbac2.unified.infrastructure.persistence.repository.RolePermissionJpaRepository;
import com.rbac2.unified.service.fullpower.domain.gateway.PermissionUsageGateway;
import com.rbac2.unified.service.port.constraint.TargetType;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Repository;

/** 通过共享 JPA 仓储查询权限的跨聚合引用。 */
@Repository
@RequiredArgsConstructor
public class JpaPermissionUsageGateway implements PermissionUsageGateway {
  private final RolePermissionJpaRepository rolePermission;
  private final ApiPermissionJpaRepository apiPermission;
  private final ConstraintMemberJpaRepository constraintMember;

  @Override
  public boolean hasRoles(Long permissionId) {
    return rolePermission.existsByPermissionId(permissionId);
  }

  @Override
  public boolean hasApis(Long permissionId) {
    return apiPermission.existsByPermissionId(permissionId);
  }

  @Override
  public boolean isReferencedByRule(Long permissionId) {
    return constraintMember.existsReference(TargetType.RP, permissionId);
  }
}
