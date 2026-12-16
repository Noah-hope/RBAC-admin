package com.rbac2.unified.service.ddd.application.app;

import static com.rbac2.unified.service.shared.ManagementFailure.Reason.NOT_FOUND;

import com.rbac2.unified.service.ddd.application.constraint.ConstraintResultMapper;
import com.rbac2.unified.service.ddd.domain.model.Api;
import com.rbac2.unified.service.ddd.domain.model.AuthorizationConstraints;
import com.rbac2.unified.service.ddd.domain.model.AuthorizationConstraints.Snapshot;
import com.rbac2.unified.service.ddd.domain.model.AuthorizationRule;
import com.rbac2.unified.service.ddd.domain.model.BusinessApplication;
import com.rbac2.unified.service.ddd.domain.model.DomainPage;
import com.rbac2.unified.service.ddd.domain.model.PermissionDefinition;
import com.rbac2.unified.service.ddd.domain.model.PermissionType;
import com.rbac2.unified.service.ddd.domain.model.ResourceStatus;
import com.rbac2.unified.service.ddd.domain.model.Role;
import com.rbac2.unified.service.ddd.domain.model.RoleHierarchy;
import com.rbac2.unified.service.ddd.domain.model.RoleType;
import com.rbac2.unified.service.ddd.domain.repository.ApiRepository;
import com.rbac2.unified.service.ddd.domain.repository.AuthorizationRuleRepository;
import com.rbac2.unified.service.ddd.domain.repository.BusinessApplicationRepository;
import com.rbac2.unified.service.ddd.domain.repository.DepartmentRepository;
import com.rbac2.unified.service.ddd.domain.repository.PermissionRepository;
import com.rbac2.unified.service.ddd.domain.repository.RoleRepository;
import com.rbac2.unified.service.ddd.domain.repository.UserRepository;
import com.rbac2.unified.service.port.api.result.ApiResult;
import com.rbac2.unified.service.port.app.ApplicationUseCase;
import com.rbac2.unified.service.port.app.command.CreateApplicationCommand;
import com.rbac2.unified.service.port.app.command.UpdateApplicationCommand;
import com.rbac2.unified.service.port.app.query.ListApplicationsQuery;
import com.rbac2.unified.service.port.app.result.ApplicationPermissionsResult;
import com.rbac2.unified.service.port.app.result.ApplicationResult;
import com.rbac2.unified.service.port.audit.gateway.OperationLogWriter;
import com.rbac2.unified.service.port.audit.gateway.OperationLogWriter.Target;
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
import java.util.Collection;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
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

  private final DepartmentRepository departments;
  private final UserRepository users;
  private final ApiRepository apis;
  private final RoleRepository roles;
  private final BusinessApplicationRepository applications;
  private final PermissionRepository permissions;
  private final OperationLogWriter recorder;
  private final AuthorizationRuleRepository rules;
  private final ConstraintResultMapper constraintMapper;
  private final AuthorizationConstraints policy = new AuthorizationConstraints();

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

  /** 修改应用名称或启停状态。仅记录实际发生的变更。 */
  @Override
  @Transactional
  public ApplicationResult update(SessionUser actor, long applicationId, UpdateApplicationCommand request) {
    String name = request.name();
    ResourceStatus status = request.status() == null ? null : ResourceStatus.valueOf(request.status());
    actor.requireTotalAdmin();
    rules.lockChanges();
    BusinessApplication application =
        applications
            .findById(applicationId)
            .orElseThrow(() -> new ManagementFailure(NOT_FOUND, "应用不存在。"));
    String oldName = application.getName();
    boolean renamed = application.rename(name);
    boolean statusChanged = application.changeStatus(status);
    if (statusChanged || renamed) {
      applications.save(application);
      Target target = new Target("APPLICATION", application.getId(), application.getName());
      if (statusChanged) {
        validateConstraints(actor, false);
        recorder.recordGlobal(actor, "修改应用状态", status.name(), target);
      }
      if (renamed) {
        recorder.recordGlobal(actor, "修改应用", "名称从「" + oldName + "」改为「" + name + "」", target);
      }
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
        .findFirst().map(entry -> result(entry, application, entries)).orElse(null);
    Map<Long, List<PermissionRefResult>> buttons = new HashMap<>();
    for (PermissionDefinition entry : entries) {
      if (entry.getParentId() != null) {
        buttons
            .computeIfAbsent(entry.getParentId(), key -> new ArrayList<>())
            .add(new PermissionRefResult(entry.getId(), entry.getName(), entry.getCode(),
                entry.getStatus().name(), entry.available(application.isActive(), entries)));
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
                        buttons.getOrDefault(menu.getId(), List.of()),
                        menu.getStatus().name(),
                        menu.available(application.isActive(), entries)))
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
    rules.lockChanges();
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
    if (!apiIds.isEmpty()) {
      permission.linkApis(apiIds, apis.findAllById(apiIds));
      permissions.save(permission);
    }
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
    return result(permission, application, permissions.findByApplication(applicationId));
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
    rules.lockChanges();
    BusinessApplication application = requireApplication(applicationId);
    PermissionDefinition permission =
        permissions
            .findInApplication(applicationId, permissionId)
            .orElseThrow(() -> new ManagementFailure(NOT_FOUND, "该应用下不存在此权限。"));

    permission.requireEditable(request.getName(), request.getCode(), request.getApiIds(),
        status, application.isPermissionCenter());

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
      changes.addFirst("状态改为 " + status.name());
    }
    if (changes.isEmpty()) {
      return result(permission, application, permissions.findByApplication(applicationId));
    }
    permissions.save(permission);
    if (statusChanged) {
      validateConstraints(actor, false);
    }
    recorder.recordGlobal(
        actor,
        "修改权限",
        "应用「" + application.getName() + "」，" + String.join("，", changes),
        new Target("PERMISSION", permission.getId(), permission.getName()));
    return result(permission, application, permissions.findByApplication(applicationId));
  }

  /** 查看指定应用下的权限及其完整关联接口。应用不存在时同样提示权限不存在。 */
  @Override
  @Transactional(readOnly = true)
  public PermissionResult getPermission(SessionUser actor, long applicationId, long permissionId) {
    actor.requireTotalAdmin();
    PermissionDefinition permission = permissions.findInApplication(applicationId, permissionId)
        .orElseThrow(() -> new ManagementFailure(NOT_FOUND, "权限不存在。"));
    return result(permission, requireApplication(applicationId), permissions.findByApplication(applicationId));
  }

  /** 读取应用，不存在时拒绝。 */
  private BusinessApplication requireApplication(long applicationId) {
    return applications
        .findById(applicationId)
        .orElseThrow(() -> new ManagementFailure(NOT_FOUND, "应用不存在。"));
  }

  /** 权限聚合 → 结果，关联接口按 ID 升序并带上各自的关联权限。 */
  private PermissionResult result(PermissionDefinition permission, BusinessApplication application,
      Collection<PermissionDefinition> entries) {
    return new PermissionResult(
        permission.getId(),
        permission.getApplicationId(),
        permission.getName(),
        permission.getCode(),
        permission.getType().name(),
        permission.getParentId(),
        apiResults(apis.findAllById(permission.getApiIds())), permission.getStatus().name(),
        permission.available(application.isActive(), entries),
        permission.getType() == PermissionType.LOGIN ? AuthorizationResult.Endpoint.login() : null);
  }

  /** 批量查询接口关联的权限。 */
  private List<ApiResult> apiResults(Collection<Api> apis) {
    List<Long> apiIds = apis.stream().map(Api::getId).toList();
    Map<Long, List<Long>> permissionIds = new HashMap<>();
    for (PermissionDefinition permission : permissions.findLinkedToApis(apiIds)) {
      for (Long apiId : permission.getApiIds()) {
        permissionIds.computeIfAbsent(apiId, key -> new ArrayList<>()).add(permission.getId());
      }
    }
    return apis.stream()
        .map(api -> result(api, permissionIds.getOrDefault(api.getId(), List.of())))
        .toList();
  }

  /** 接口聚合 → 结果；权限仓储按 ID 升序返回，因此关联权限 ID 已是升序。 */
  private static ApiResult result(Api api, List<Long> permissionIds) {
    return new ApiResult(
        api.getId(),
        api.getApplicationId(),
        api.getOperationId(),
        api.getHttpMethod(),
        api.getPath(),
        List.copyOf(permissionIds));
  }

  /** 使用事务中的授权结果检查所有受影响规则。 */
  private void validateConstraints(SessionUser actor, boolean assignmentsOnly) {
    List<AuthorizationRule> active = rules.findActive();
    if (!policy.hasApplicableRules(active, assignmentsOnly)) {
      return;
    }
    List<Role> currentRoles = roles.findAll();
    Snapshot state = new Snapshot(currentRoles, RoleHierarchy.of(currentRoles),
        users.findAll(), permissions.loadCatalog());
    Set<Long> scope = actor.totalAdmin() ? null : departments.loadTree().scopeOf(actor);
    constraintMapper.rejectIfAny(policy.evaluateVisible(active, state, assignmentsOnly, scope));
  }
}
