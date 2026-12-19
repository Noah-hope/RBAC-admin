package com.rbac2.unified.infrastructure.persistence.gateway.fullpower;

import com.rbac2.unified.infrastructure.persistence.repository.ConstraintMemberJpaRepository;
import com.rbac2.unified.infrastructure.persistence.repository.UserRoleJpaRepository;
import com.rbac2.unified.service.fullpower.domain.gateway.RoleUsageGateway;
import com.rbac2.unified.service.port.constraint.TargetType;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Repository;

/** 通过共享 JPA 仓储查询角色的跨聚合引用。 */
@Repository
@RequiredArgsConstructor
public class JpaRoleUsageGateway implements RoleUsageGateway {
  private final UserRoleJpaRepository userRole;
  private final ConstraintMemberJpaRepository constraintMember;

  @Override
  public boolean hasUsers(Long roleId) {
    return userRole.existsByRoleId(roleId);
  }

  @Override
  public boolean isReferencedByRule(Long roleId) {
    return constraintMember.existsReference(TargetType.UR, roleId);
  }
}
