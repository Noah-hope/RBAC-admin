package com.rbac2.unified.infrastructure.persistence.gateway.shared;

import com.rbac2.unified.infrastructure.persistence.repository.UserJpaRepository;
import com.rbac2.unified.service.port.department.DepartmentUsageGateway;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Repository;

/** 通过共享 JPA 仓储查询部门的跨聚合引用。 */
@Repository
@RequiredArgsConstructor
public class JpaDepartmentUsageGateway implements DepartmentUsageGateway {
  private final UserJpaRepository user;

  @Override
  public boolean hasUsers(Long departmentId) {
    return user.existsByDepartmentId(departmentId);
  }
}
