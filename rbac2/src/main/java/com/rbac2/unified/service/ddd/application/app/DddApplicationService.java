package com.rbac2.unified.service.ddd.application.app;

import static com.rbac2.unified.service.shared.ManagementFailure.Reason.INVALID_REQUEST;
import static com.rbac2.unified.service.shared.ManagementFailure.Reason.NOT_FOUND;

import com.rbac2.unified.service.ddd.application.api.DddApiService;
import com.rbac2.unified.service.ddd.application.constraint.DddConstraintService;
import com.rbac2.unified.service.ddd.domain.model.BusinessApplication;
import com.rbac2.unified.service.ddd.domain.model.DomainPage;
import com.rbac2.unified.service.ddd.domain.model.PermissionDefinition;
import com.rbac2.unified.service.ddd.domain.model.PermissionType;
import com.rbac2.unified.service.ddd.domain.model.ResourceStatus;
import com.rbac2.unified.service.ddd.domain.model.Role;
import com.rbac2.unified.service.ddd.domain.model.RoleType;
import com.rbac2.unified.service.ddd.domain.repository.ApiRepository;
import com.rbac2.unified.service.ddd.domain.repository.BusinessApplicationRepository;
import com.rbac2.unified.service.ddd.domain.repository.PermissionRepository;
import com.rbac2.unified.service.ddd.domain.repository.RoleRepository;
import com.rbac2.unified.service.port.app.ApplicationUseCase;
import com.rbac2.unified.service.port.app.command.CreateApplicationCommand;
import com.rbac2.unified.service.port.app.command.UpdateApplicationCommand;
import com.rbac2.unified.service.port.app.query.ListApplicationsQuery;
import com.rbac2.unified.service.port.app.result.ApplicationPermissionsResult;
import com.rbac2.unified.service.port.app.result.ApplicationResult;
import com.rbac2.unified.service.port.audit.gateway.OperationLogWriter.Target;
import com.rbac2.unified.service.port.audit.gateway.OperationLogWriter;
import com.rbac2.unified.service.port.permission.command.CreatePermissionCommand;
import com.rbac2.unified.service.port.permission.command.UpdatePermissionCommand;
import com.rbac2.unified.service.port.permission.result.AuthorizationResult;
import com.rbac2.unified.service.port.permission.result.MenuNodeResult;
import com.rbac2.unified.service.port.permission.result.PermissionRefResult;
import com.rbac2.unified.service.port.permission.result.PermissionResult;
import com.rbac2.unified.service.port.shared.result.PageResult;
import com.rbac2.unified.service.shared.ManagementFailure;
import com.rbac2.unified.service.shared.SessionUser;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import lombok.RequiredArgsConstructor;
import org.springframework.context.annotation.Profile;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * 管理业务应用及其权限树，写操作仅限总管理员。
 *
 * <p>只负责编排：检查操作者身份、读取应用、调用应用聚合的业务方法、保存、写全局操作记录。
 * 编码生成和改名规则在 {@link BusinessApplication}，名称和编码重复由仓储翻译。
 */
@Service
@Profile("ddd")
@RequiredArgsConstructor
public class DddApplicationService implements ApplicationUseCase {

  private final ApiRepository apis;
  private final RoleRepository roles;
  private final DddApiService apiResults;
  private final BusinessApplicationRepository applications;
  private final PermissionRepository permissions;
  private final OperationLogWriter recorder;
  private final DddConstraintService constraints;

  /** 按 ID 升序分页查询应用。 */
  @Override
  @Transactional(readOnly = true)
  public PageResult<ApplicationResult> list(SessionUser actor, ListApplicationsQuery query) {
    int page = query.page();
    int pageSize = query.pageSize();
    actor.requireTotalAdmin();
    DomainPage<BusinessApplication> found = applications.findPage(page, pageSize);
    return new PageResult<>(
        found.items().stream().map(DddApplicationService::applicationResult).toList(), page, pageSize, found.total());
  }

  /** 登记应用，未填写编码时由应用聚合生成，写入全局操作记录。 */
  @Override
  @Transactional
  public ApplicationResult create(SessionUser actor, CreateApplicationCommand request) {
    String name = request.getName();
    String code = request.getCode();
    actor.requireTotalAdmin();
    BusinessApplication application = BusinessApplication.register(name, code);
    applications.save(application);
    permissions.save(PermissionDefinition.loginFor(application.getId()));
    recorder.recordGlobal(
        actor,
        "新增应用",
        "登记应用「" + application.getName() + "」",
        new Target("APPLICATION", application.getId(), application.getName()));
    return applicationResult(application);
  }

  /** 修改应用名称，编码不变；名称有实际变化才写操作记录。 */
  @Override
  @Transactional
  public ApplicationResult rename(SessionUser actor, long applicationId, UpdateApplicationCommand request) {
    String name = request.name();
    ResourceStatus status = request.status() == null ? null : ResourceStatus.valueOf(request.status());
    actor.requireTotalAdmin();
    constraints.lockChanges();
    BusinessApplication application =
        applications
            .findById(applicationId)
            .orElseThrow(() -> new ManagementFailure(NOT_FOUND, "应用不存在。"));
    String oldName = application.getName();
    boolean renamed = application.rename(name);
    boolean statusChanged = application.changeStatus(status);
    if (statusChanged || renamed) {
      applications.save(application);
      if (statusChanged) {
        constraints.validate(actor, false);
      }
      recorder.recordGlobal(
          actor,
          statusChanged ? "修改应用状态" : "修改应用",
          statusChanged ? status.name() : "名称从「" + oldName + "」改为「" + name + "」",
          new Target("APPLICATION", application.getId(), application.getName()));
    }
    return applicationResult(application);
  }

  /** 由应用聚合逐字段转换。 */
  private static ApplicationResult applicationResult(BusinessApplication application) {
    return new ApplicationResult(application.getId(), application.getName(), application.getCode(), application.getStatus().name());
  }

  /** 应用的完整权限树：菜单按 ID 升序，各菜单下的按钮按 ID 升序。 */
  @Override
  @Transactional(readOnly = true)
  public ApplicationPermissionsResult permissionTree(SessionUser actor, long applicationId) {
    actor.requireTotalAdmin();
    BusinessApplication application = requireApplication(applicationId);
    List<PermissionDefinition> entries = permissions.findByApplication(applicationId);
    PermissionResult login = entries.stream().filter(entry -> entry.getType() == PermissionType.LOGIN)
        .findFirst().map(entry -> result(entry, application)).orElse(null);
    Map<Long, List<PermissionRefResult>> buttons = new HashMap<>();
    for (PermissionDefinition entry : entries) {
      if (entry.getParentId() != null) {
        buttons
            .computeIfAbsent(entry.getParentId(), key -> new ArrayList<>())
            .add(new PermissionRefResult(entry.getId(), entry.getName(), entry.getCode()));
      }
    }
    return new ApplicationPermissionsResult(
        application.getId(),
        application.getName(),
        entries.stream()
            .filter(PermissionDefinition::isMenu)
            .map(
                menu ->
                    new MenuNodeResult(
                        menu.getId(),
                        menu.getName(),
                        menu.getCode(),
                        buttons.getOrDefault(menu.getId(), List.of())))
            .toList(), application.getStatus().name(), login);
  }

  /**
   * 登记菜单或按钮权限及其接口关联，写入全局操作记录。
   *
   * <p>权限中心的新权限同时授予总管理员角色，与权限在同一事务保存。
   *
   * <p>校验顺序与结构化后端一致：上下级规则 → 标识唯一（保存权限时由数据库约束发现，409）→ 接口关联（400）。
   * 关联不合法时整个事务回滚，已插入的权限行不会保留。
   */
  @Override
  @Transactional
  public PermissionResult createPermission(
      SessionUser actor, long applicationId, CreatePermissionCommand request) {
    List<Long> apiIds = request.getApiIds() == null ? List.of() : request.getApiIds();
    actor.requireTotalAdmin();
    BusinessApplication application = requireApplication(applicationId);
    PermissionDefinition parent =
        request.getParentId() == null ? null : permissions.findById(request.getParentId()).orElse(null);
    PermissionDefinition permission =
        PermissionDefinition.register(
            applicationId,
            request.getName(),
            request.getCode(),
            PermissionType.valueOf(request.getType()),
            request.getParentId(),
            parent);
    permissions.save(permission);
    permission.linkApis(apiIds, apis.findAllById(apiIds));
    permissions.save(permission);
    if (application.isPermissionCenter()) {
      Role totalAdmin = roles.findByType(RoleType.TOTAL_ADMIN).orElseThrow();
      totalAdmin.grantNewlyRegisteredPermission(permission.getId());
      roles.save(totalAdmin);
    }
    recorder.recordGlobal(
        actor,
        "新增权限",
        "应用「" + application.getName() + "」，权限标识 " + permission.getCode(),
        new Target("PERMISSION", permission.getId(), permission.getName()));
    return result(permission, application);
  }

  /**
   * 修改权限名称、标识和接口关联；类型、所属应用和所属菜单不变。
   *
   * <p>提交 apiIds 时完整替换关联并记为"更新API关联"；有任何变化才写操作记录。
   */
  @Override
  @Transactional
  public PermissionResult updatePermission(
      SessionUser actor, long applicationId, long permissionId, UpdatePermissionCommand request) {
    ResourceStatus status = request.getStatus() == null ? null : ResourceStatus.valueOf(request.getStatus());
    actor.requireTotalAdmin();
    constraints.lockChanges();
    BusinessApplication application = requireApplication(applicationId);
    PermissionDefinition permission =
        permissions
            .findInApplication(applicationId, permissionId)
            .orElseThrow(() -> new ManagementFailure(NOT_FOUND, "该应用下不存在此权限。"));
    if (request.getName() == null && request.getCode() == null && request.getApiIds() == null && status == null) {
      throw new ManagementFailure(INVALID_REQUEST, "请填写要修改的权限名称或标识。");
    }

    permission.requireEditable(request.getCode(), request.getApiIds(), status, application.isPermissionCenter());

    List<String> changes = new ArrayList<>();
    if (request.getApiIds() != null) {
      permission.linkApis(request.getApiIds(), apis.findAllById(request.getApiIds()));
      changes.add("更新API关联");
    }
    String oldName = permission.getName();
    if (request.getName() != null && permission.rename(request.getName()))
      changes.add("名称从「" + oldName + "」改为「" + request.getName() + "」");
    String oldCode = permission.getCode();
    if (request.getCode() != null && permission.recode(request.getCode()))
      changes.add("标识从 " + oldCode + " 改为 " + request.getCode());
    boolean statusChanged = permission.changeStatus(status);
    if (statusChanged) {
      changes.add("修改权限状态");
    }
    permissions.save(permission);
    if (statusChanged) {
      constraints.validate(actor, false);
    }
    if (!changes.isEmpty())
      recorder.recordGlobal(
          actor,
          "修改权限",
          "应用「" + application.getName() + "」，" + String.join("，", changes),
          new Target("PERMISSION", permission.getId(), permission.getName()));
    return result(permission, application);
  }

  /** 查看指定应用下的权限及其完整关联接口。应用不存在时同样提示权限不存在。 */
  @Override
  @Transactional(readOnly = true)
  public PermissionResult getPermission(SessionUser actor, long applicationId, long permissionId) {
    actor.requireTotalAdmin();
    PermissionDefinition permission = permissions.findInApplication(applicationId, permissionId)
        .orElseThrow(() -> new ManagementFailure(NOT_FOUND, "权限不存在。"));
    return result(permission, requireApplication(applicationId));
  }

  /** 读取应用，不存在时拒绝。 */
  private BusinessApplication requireApplication(long applicationId) {
    return applications
        .findById(applicationId)
        .orElseThrow(() -> new ManagementFailure(NOT_FOUND, "应用不存在。"));
  }

  /** 权限聚合 → 结果，关联接口按 ID 升序并带上各自的关联权限。 */
  private PermissionResult result(PermissionDefinition permission, BusinessApplication application) {
    return new PermissionResult(
        permission.getId(),
        permission.getApplicationId(),
        permission.getName(),
        permission.getCode(),
        permission.getType().name(),
        permission.getParentId(),
        apiResults.results(apis.findAllById(permission.getApiIds())), permission.getStatus().name(),
        application.isActive() && permission.getStatus() == ResourceStatus.ACTIVE,
        permission.getType() == PermissionType.LOGIN ? AuthorizationResult.Endpoint.login() : null);
  }
}
