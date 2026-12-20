package com.rbac2.unified.service.ddd.application.app;

import com.rbac2.unified.service.ddd.domain.gateway.PermissionCatalogGateway;
import com.rbac2.unified.service.ddd.domain.model.AuthorizationConstraints;
import com.rbac2.unified.service.ddd.domain.model.BusinessApplication;
import com.rbac2.unified.service.ddd.domain.model.PermissionCatalog;
import com.rbac2.unified.service.ddd.domain.repository.AuthorizationRuleRepository;
import com.rbac2.unified.service.ddd.domain.repository.BusinessApplicationRepository;
import com.rbac2.unified.service.ddd.domain.repository.LoginSessionRepository;
import com.rbac2.unified.service.ddd.domain.repository.RoleRepository;
import com.rbac2.unified.service.port.app.ApplicationUsageGateway;
import com.rbac2.unified.service.port.app.ApplicationUseCase;
import com.rbac2.unified.service.port.app.command.CreateApplicationCommand;
import com.rbac2.unified.service.port.app.result.ApplicationResult;
import com.rbac2.unified.service.port.common.ResourceStatus;
import com.rbac2.unified.service.port.error.BusinessException;
import java.util.List;
import lombok.RequiredArgsConstructor;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** 登记和维护接入应用，协调状态变更后的授权校验。 */
@Service
@Transactional(readOnly = true)
@RequiredArgsConstructor
@ConditionalOnProperty(name = "app.backend-strategy", havingValue = "ddd")
public class DddBusinessApplicationService implements ApplicationUseCase {

  private final BusinessApplicationRepository applications;
  private final LoginSessionRepository sessions;
  private final AuthorizationRuleRepository rules;
  private final RoleRepository roles;
  private final AuthorizationConstraints constraints;
  private final ApplicationUsageGateway usageGateway;
  private final PermissionCatalogGateway permissionCatalogGateway;

  /** 列出全部接入应用。 */
  @Override
  public List<ApplicationResult> listApplications() {
    return applications.findAll().stream().map(this::toResult).toList();
  }

  /** 查询应用详情。 */
  @Override
  public ApplicationResult getApplication(Long id) {
    return toResult(requireApplication(id));
  }

  /** 按唯一编码登记应用，登录权限由管理员另行配置。 */
  @Override
  @Transactional
  public ApplicationResult createApplication(CreateApplicationCommand command) {
    if (applications.findByCode(command.code()).isPresent()) {
      throw BusinessException.conflict("应用编码已存在");
    }
    BusinessApplication app = BusinessApplication.register(command.code(), command.name());
    return toResult(applications.save(app));
  }

  /** 修改应用名称，保留接入编码。 */
  @Override
  @Transactional
  public ApplicationResult updateApplication(Long id, String name) {
    BusinessApplication app = requireApplication(id);
    app.rename(name);
    return toResult(applications.save(app));
  }

  /** 仅在启停状态变化时保存应用，并在同一事务中校验角色权限。 */
  @Override
  @Transactional
  public ApplicationResult changeApplicationStatus(Long id, ResourceStatus status) {
    BusinessApplication app = requireApplication(id);
    if (!app.changeStatus(status)) {
      return toResult(app);
    }
    BusinessApplication saved = applications.save(app);
    PermissionCatalog catalog = permissionCatalogGateway.loadAll();
    constraints.requireValidRolePermissions(rules.findAll(), roles.findAll(), catalog);
    return toResult(saved);
  }

  /** 删除无权限和接口的应用，同时清除它的全部会话。 */
  @Override
  @Transactional
  public void deleteApplication(Long id) {
    BusinessApplication app = requireApplication(id);
    app.requireDeletable(usageGateway.hasPermissions(id), usageGateway.hasApis(id));
    sessions.deleteByApplicationId(id);
    applications.delete(app);
  }

  private BusinessApplication requireApplication(Long id) {
    return applications.findById(id).orElseThrow(() -> BusinessException.notFound("应用不存在"));
  }

  private ApplicationResult toResult(BusinessApplication app) {
    return new ApplicationResult(app.getId(), app.getStatus(), app.getName(), app.getCode());
  }
}
