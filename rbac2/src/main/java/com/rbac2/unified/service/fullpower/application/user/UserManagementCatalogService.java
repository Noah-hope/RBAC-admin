package com.rbac2.unified.service.fullpower.application.user;

import com.rbac2.unified.service.fullpower.domain.constraint.AuthorizationChanges;
import com.rbac2.unified.service.fullpower.application.department.DepartmentCatalogService;
import com.rbac2.unified.service.fullpower.domain.user.ManagedUserRepository;
import com.rbac2.unified.service.fullpower.domain.user.UserManagement;
import com.rbac2.unified.service.port.audit.gateway.OperationLogWriter;
import com.rbac2.unified.service.port.auth.gateway.PasswordHasher;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.context.annotation.Profile;

/** 为管理用例装配账户管理模型。 */
@Service
@RequiredArgsConstructor
@Profile("fullpower")
class UserManagementCatalogService {
  private final ManagedUserRepository users;
  private final DepartmentCatalogService departments;
  private final PasswordHasher passwords;
  private final AuthorizationChanges constraints;
  private final OperationLogWriter audit;

  UserManagement directory() {
    return new UserManagement(users, departments.directory(), passwords, constraints, audit);
  }
}
