package com.rbac2.unified.service.structured.app;

import com.rbac2.unified.infrastructure.persistence.entity.ApplicationEntity;
import com.rbac2.unified.infrastructure.persistence.repository.ApiJpaRepository;
import com.rbac2.unified.infrastructure.persistence.repository.ApplicationJpaRepository;
import com.rbac2.unified.infrastructure.persistence.repository.PermissionJpaRepository;
import com.rbac2.unified.infrastructure.persistence.repository.SessionJpaRepository;
import com.rbac2.unified.service.port.app.ApplicationUseCase;
import com.rbac2.unified.service.port.app.command.CreateApplicationCommand;
import com.rbac2.unified.service.port.app.result.ApplicationResult;
import com.rbac2.unified.service.port.common.ResourceStatus;
import com.rbac2.unified.service.port.error.BusinessException;
import com.rbac2.unified.service.structured.constraint.StructuredConstraints;
import java.util.List;
import lombok.RequiredArgsConstructor;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** 维护接入应用，删除前检查关联资源。 */
@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
@ConditionalOnProperty(name = "app.backend-strategy", havingValue = "structured", matchIfMissing = true)
public class StructuredApplicationService implements ApplicationUseCase {
  private final ApplicationJpaRepository applications;
  private final ApiJpaRepository apis;
  private final PermissionJpaRepository permissions;
  private final SessionJpaRepository sessions;
  private final StructuredConstraints constraints;

  @Override
  public List<ApplicationResult> listApplications() {
    return applications.findAll().stream().map(this::toResult).toList();
  }

  @Override
  public ApplicationResult getApplication(Long id) {
    return toResult(requireApplication(id));
  }

  @Override
  @Transactional
  public ApplicationResult createApplication(CreateApplicationCommand command) {
    if (applications.findByCode(command.code()).isPresent()) {
      throw BusinessException.conflict("应用编码已存在");
    }
    ApplicationEntity app = new ApplicationEntity();
    app.setCode(command.code());
    app.setName(command.name());
    app.setStatus(ResourceStatus.ACTIVE);
    return toResult(applications.save(app));
  }

  @Override
  @Transactional
  public ApplicationResult updateApplication(Long id, String name) {
    ApplicationEntity app = requireApplication(id);
    app.setName(name);
    return toResult(app);
  }

  @Override
  @Transactional
  public ApplicationResult changeApplicationStatus(Long id, ResourceStatus status) {
    ApplicationEntity app = requireApplication(id);
    app.setStatus(status);
    constraints.validateRolePermissions();
    return toResult(app);
  }

  @Override
  @Transactional
  public void deleteApplication(Long id) {
    ApplicationEntity app = requireApplication(id);
    if (permissions.existsByApplicationId(id) || apis.existsByApplicationId(id)) {
      throw BusinessException.conflict("请先删除应用下的权限和接口");
    }
    sessions.deleteByApplicationId(id);
    applications.delete(app);
  }

  private ApplicationEntity requireApplication(Long id) {
    return applications.findById(id).orElseThrow(() -> BusinessException.notFound("应用不存在"));
  }

  private ApplicationResult toResult(ApplicationEntity app) {
    return new ApplicationResult(app.getId(), app.getStatus(), app.getName(), app.getCode());
  }
}
