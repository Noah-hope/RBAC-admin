package com.rbac2.unified.service.ddd.application.app;

import com.rbac2.unified.service.ddd.domain.model.AuthorizationConstraints;
import com.rbac2.unified.service.ddd.domain.model.BusinessApplication;
import com.rbac2.unified.service.ddd.domain.model.PermissionCatalog;
import com.rbac2.unified.service.ddd.domain.repository.AuthorizationRuleRepository;
import com.rbac2.unified.service.ddd.domain.repository.BusinessApplicationRepository;
import com.rbac2.unified.service.ddd.domain.repository.LoginSessionRepository;
import com.rbac2.unified.service.ddd.domain.repository.PermissionRepository;
import com.rbac2.unified.service.ddd.domain.repository.RoleRepository;
import com.rbac2.unified.service.port.app.ApplicationUseCase;
import com.rbac2.unified.service.port.app.command.CreateApplicationCommand;
import com.rbac2.unified.service.port.app.result.ApplicationResult;
import com.rbac2.unified.service.port.common.Authorization;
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
public class BusinessApplicationService implements ApplicationUseCase {

  private final Authorization authorization;
  private final BusinessApplicationRepository applications;
  private final LoginSessionRepository sessions;
  private final AuthorizationRuleRepository rules;
  private final RoleRepository roles;
  private final PermissionRepository permissions;
  private final AuthorizationConstraints constraints;

  /** 列出全部接入应用。 */
  @Override
  public List<ApplicationResult> listApplications() {
    if (!authorization.canAccessApi("listApplications")) {
      throw BusinessException.forbidden("无权执行该操作");
    }
    return applications.findAll().stream().map(this::toResult).toList();
  }

  /** 查询应用详情。 */
  @Override
  public ApplicationResult getApplication(Long id) {
    if (!authorization.canAccessApi("getApplication")) {
      throw BusinessException.forbidden("无权执行该操作");
    }
    return toResult(requireApplication(id));
  }

  /** 按唯一编码登记应用，登录权限由管理员另行配置。 */
  @Override
  @Transactional
  public ApplicationResult createApplication(CreateApplicationCommand command) {
    if (!authorization.canAccessApi("createApplication")) {
      throw BusinessException.forbidden("无权执行该操作");
    }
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
    if (!authorization.canAccessApi("updateApplication")) {
      throw BusinessException.forbidden("无权执行该操作");
    }
    BusinessApplication app = requireApplication(id);
    app.rename(name);
    return toResult(applications.save(app));
  }

  /** 在同一事务中校验启停后的角色权限。 */
  @Override
  @Transactional
  public ApplicationResult changeApplicationStatus(Long id, ResourceStatus status) {
    if (!authorization.canAccessApi("changeApplicationStatus")) {
      throw BusinessException.forbidden("无权执行该操作");
    }
    BusinessApplication app = requireApplication(id);
    app.changeStatus(status);
    BusinessApplication saved = applications.save(app);
    PermissionCatalog catalog = PermissionCatalog.forApplications(permissions.findAll(), applications.findAll());
    constraints.requireValidRolePermissions(rules.findAll(), roles.findAll(), catalog);
    return toResult(saved);
  }

  /** 删除无权限和接口的应用，同时清除它的全部会话。 */
  @Override
  @Transactional
  public void deleteApplication(Long id) {
    if (!authorization.canAccessApi("deleteApplication")) {
      throw BusinessException.forbidden("无权执行该操作");
    }
    BusinessApplication app = requireApplication(id);
    app.requireDeletable(applications.hasPermissions(id), applications.hasApis(id));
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
