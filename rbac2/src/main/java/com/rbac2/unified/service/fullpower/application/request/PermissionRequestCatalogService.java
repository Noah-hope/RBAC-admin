package com.rbac2.unified.service.fullpower.application.request;

import com.rbac2.unified.service.fullpower.application.department.DepartmentCatalogService;
import com.rbac2.unified.service.fullpower.domain.constraint.AuthorizationChanges;
import com.rbac2.unified.service.fullpower.domain.permission.PendingPermissionRequests;
import com.rbac2.unified.service.fullpower.domain.request.PermissionRequestRepository;
import com.rbac2.unified.service.fullpower.domain.request.PermissionRequests;
import com.rbac2.unified.service.fullpower.domain.role.RoleRepository;
import com.rbac2.unified.service.port.audit.gateway.OperationLogWriter;
import com.rbac2.unified.service.shared.SessionUser;
import lombok.RequiredArgsConstructor;
import org.springframework.context.annotation.Profile;
import org.springframework.stereotype.Service;

/** 将申请与本次操作人、组织目录及授权端口绑定。 */
@Service
@Profile("fullpower")
@RequiredArgsConstructor
class PermissionRequestCatalogService {
  private final PermissionRequestRepository requests;
  private final PendingPermissionRequests permissions;
  private final RoleRepository roles;
  private final DepartmentCatalogService departments;
  private final AuthorizationChanges constraints;
  private final OperationLogWriter audit;

  PermissionRequests forActor(SessionUser actor) {
    return new PermissionRequests(actor, requests, permissions, roles, departments.directory(), constraints, audit);
  }
}
