package com.rbac2.unified.service.fullpower.application.app;

import com.rbac2.unified.service.fullpower.domain.app.ApplicationRepository;
import com.rbac2.unified.service.fullpower.domain.app.ManagedApplication;
import com.rbac2.unified.service.fullpower.domain.constraint.AuthorizationChanges;
import com.rbac2.unified.service.port.audit.gateway.OperationLogWriter;
import com.rbac2.unified.service.shared.ManagementFailure;
import lombok.RequiredArgsConstructor;
import org.springframework.context.annotation.Profile;
import org.springframework.stereotype.Service;
import static com.rbac2.unified.service.shared.ManagementFailure.Reason.NOT_FOUND;

/** 重建指定应用并装配其权限目录所需的端口。 */
@Service
@Profile("fullpower")
@RequiredArgsConstructor
public class ApplicationCatalogService {
  private final ApplicationRepository applications;
  private final AuthorizationChanges constraints;
  private final OperationLogWriter audit;

  ManagedApplication load(long id, String missingMessage) {
    return new ManagedApplication(applications.find(id)
        .orElseThrow(() -> new ManagementFailure(NOT_FOUND, missingMessage)), applications, constraints, audit);
  }
}
