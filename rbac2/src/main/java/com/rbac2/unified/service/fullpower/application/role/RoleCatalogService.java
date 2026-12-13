package com.rbac2.unified.service.fullpower.application.role;

import com.rbac2.unified.service.fullpower.domain.constraint.AuthorizationChanges;
import com.rbac2.unified.service.fullpower.domain.permission.PendingPermissionRequests;
import com.rbac2.unified.service.fullpower.domain.permission.PermissionSettlement;
import com.rbac2.unified.service.fullpower.domain.role.RoleConfiguration;
import com.rbac2.unified.service.fullpower.domain.role.RoleRepository;
import com.rbac2.unified.service.port.audit.gateway.OperationLogWriter;
import lombok.RequiredArgsConstructor;
import org.springframework.context.annotation.Profile;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

/** 为角色管理和审批装配同一套角色配置能力。 */
@Service
@Profile("fullpower")
@RequiredArgsConstructor
public class RoleCatalogService {
  private final RoleRepository roles;
  private final AuthorizationChanges constraints;
  private final PendingPermissionRequests pending;
  private final OperationLogWriter audit;

  /** 在加载角色或待审批内容之前取得现有授权写锁。 */
  @Transactional(propagation = Propagation.MANDATORY)
  public RoleConfiguration forChange() {
    constraints.lockChanges();
    return new RoleConfiguration(roles, constraints, new PermissionSettlement(pending), audit);
  }
}
