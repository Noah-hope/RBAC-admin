package com.rbac2.unified.service.fullpower.application.lifecycle;

import com.rbac2.unified.service.fullpower.domain.collaboration.ResourceRemovalDependencies;
import com.rbac2.unified.service.fullpower.domain.gateway.AuthorizationChanges;
import com.rbac2.unified.service.fullpower.domain.model.DepartmentTree;
import com.rbac2.unified.service.fullpower.domain.model.ResourceRemoval;
import com.rbac2.unified.service.fullpower.domain.repository.DepartmentRepository;
import com.rbac2.unified.service.fullpower.domain.repository.ResourceRemovalRepository;
import com.rbac2.unified.service.port.audit.gateway.OperationLogWriter;
import lombok.RequiredArgsConstructor;
import org.springframework.context.annotation.Profile;
import org.springframework.stereotype.Service;

/** 装配资源删除所需的引用查询、部门范围和审计能力。 */
@Service
@Profile("fullpower")
@RequiredArgsConstructor
public class LifecycleCatalogService {
  private final ResourceRemovalRepository repository;
  private final DepartmentRepository departments;
  private final AuthorizationChanges constraints;
  private final OperationLogWriter audit;

  ResourceRemoval removal() {
    return new ResourceRemoval(new ResourceRemovalDependencies(repository, new DepartmentTree(departments),
        constraints, audit));
  }
}
