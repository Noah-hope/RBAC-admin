package com.rbac2.unified.service.structured.app;

import static com.rbac2.unified.service.shared.ManagementFailure.Reason.INVALID_REQUEST;
import static com.rbac2.unified.service.shared.ManagementFailure.Reason.NOT_FOUND;

import cn.edu.xmu.clonefactory.util.CloneFactory;
import com.rbac2.unified.infrastructure.persistence.UniqueConstraints;
import com.rbac2.unified.infrastructure.persistence.entity.BusinessApplication;
import com.rbac2.unified.infrastructure.persistence.entity.OperationLogTarget;
import com.rbac2.unified.infrastructure.persistence.entity.Permission;
import com.rbac2.unified.infrastructure.persistence.entity.Role;
import com.rbac2.unified.infrastructure.persistence.entity.RolePermission;
import com.rbac2.unified.infrastructure.persistence.mapper.ApplicationMapper;
import com.rbac2.unified.infrastructure.persistence.mapper.PermissionMapper;
import com.rbac2.unified.infrastructure.persistence.mapper.RoleMapper;
import com.rbac2.unified.infrastructure.persistence.mapper.RolePermissionMapper;
import com.rbac2.unified.service.port.app.ApplicationUseCase;
import com.rbac2.unified.service.port.app.command.CreateApplicationCommand;
import com.rbac2.unified.service.port.app.command.UpdateApplicationCommand;
import com.rbac2.unified.service.port.app.query.ListApplicationsQuery;
import com.rbac2.unified.service.port.app.result.ApplicationPermissionsResult;
import com.rbac2.unified.service.port.app.result.ApplicationResult;
import com.rbac2.unified.service.port.auth.gateway.RolePermissionIntegrity;
import com.rbac2.unified.service.port.permission.command.CreatePermissionCommand;
import com.rbac2.unified.service.port.permission.command.UpdatePermissionCommand;
import com.rbac2.unified.service.port.permission.result.MenuNodeResult;
import com.rbac2.unified.service.port.permission.result.PermissionRefResult;
import com.rbac2.unified.service.port.permission.result.PermissionResult;
import com.rbac2.unified.service.port.shared.result.PageResult;
import com.rbac2.unified.service.shared.ManagementFailure;
import com.rbac2.unified.service.shared.SessionUser;
import com.rbac2.unified.service.structured.api.StructuredApiService;
import com.rbac2.unified.service.structured.audit.StructuredOperationLogService;
import com.rbac2.unified.service.structured.constraint.StructuredConstraintService;
import com.rbac2.unified.service.structured.permission.StructuredRolePermissionService;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.context.annotation.Profile;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * 应用与权限管理：总管理员登记业务应用，维护应用下的菜单、按钮权限及其 API 关联。
 */
@Service
@Profile("structured")
@RequiredArgsConstructor
public class StructuredApplicationService implements ApplicationUseCase {

  private static final String APPLICATION_NAME_UNIQUE = "uq_application_name";

  private static final String APPLICATION_NAME_TAKEN = "该应用名称已存在。";

  private static final String PERMISSION_CODE_UNIQUE = "uq_permission_application_code";

  private static final String PERMISSION_CODE_TAKEN = "该应用内已存在相同的权限标识。";

  private final ApplicationMapper applications;
  private final StructuredConstraintService constraints;
  private final StructuredRolePermissionService effective;
  private final RolePermissionIntegrity<Role> integrity;

  private final PermissionMapper permissions;

  private final StructuredOperationLogService operationLogs;

  private final StructuredApiService apis;

  private final RoleMapper roles;

  private final RolePermissionMapper grants;

  /**
   * 分页查询已登记的应用。
   *
   * @param actor 当前操作人，必须是总管理员
   * @param page 页码，从 1 开始
   * @param pageSize 每页条数
   * @return 按 ID 排序的一页应用
   */
  @Transactional(readOnly = true)
  @Override
  public PageResult<ApplicationResult> list(SessionUser actor, ListApplicationsQuery query) {
    int page = query.page();
    int pageSize = query.pageSize();
    actor.requireTotalAdmin();
    Page<BusinessApplication> result =
        applications.findAll(PageRequest.of(page - 1, pageSize, Sort.by("id")));
    List<ApplicationResult> items =
        result.stream()
            .map(app -> new ApplicationResult(app.getId(), app.getName(), app.getCode(), app.getStatus()))
            .toList();
    return new PageResult<>(items, page, pageSize, result.getTotalElements());
  }

  /**
   * 登记应用。未给出应用编码时生成随机编码。
   *
   * @param actor 当前操作人，必须是总管理员
   * @param request 应用名称和可选编码
   * @return 登记后的应用
   * @throws ManagementFailure 应用名称重复时为 DUPLICATE
   */
  @Transactional
  @Override
  public ApplicationResult create(SessionUser actor, CreateApplicationCommand request) {
    actor.requireTotalAdmin();
    BusinessApplication app = CloneFactory.copy(new BusinessApplication(), request);
    app.setCode(request.getCode() == null ? "app-" + UUID.randomUUID() : request.getCode());
    UniqueConstraints.saveAndFlush(applications, app, APPLICATION_NAME_UNIQUE, APPLICATION_NAME_TAKEN);
    Permission login = new Permission();
    login.setApplicationId(app.getId());
    login.setType(Permission.LOGIN);
    login.setCode(Permission.LOGIN_CODE);
    login.setName("登录应用");
    permissions.save(login);
    operationLogs.recordGlobalChange(
        actor,
        "新增应用",
        "登记应用「" + app.getName() + "」",
        OperationLogTarget.APPLICATION,
        app.getId(),
        app.getName());
    return new ApplicationResult(app.getId(), app.getName(), app.getCode(), app.getStatus());
  }

  /**
   * 修改应用名称或启停状态。
   *
   * @param actor 当前操作人，必须是总管理员
   * @param applicationId 应用 ID
   * @param request 新名称或启停状态
   * @return 修改后的应用
   * @throws ManagementFailure 应用不存在为 NOT_FOUND，名称重复为 DUPLICATE
   */
  @Transactional
  @Override
  public ApplicationResult update(SessionUser actor, long applicationId, UpdateApplicationCommand request) {
    actor.requireTotalAdmin();
    constraints.lockForChange();
    BusinessApplication app = requireApplication(applicationId);
    boolean statusChanged = request.status() != null && !request.status().equals(app.getStatus());
    if (statusChanged && BusinessApplication.PERMISSION_CENTER.equals(app.getCode())) {
      throw new ManagementFailure(ManagementFailure.Reason.FORBIDDEN, "权限中心应用保持启用。");
    }
    String oldName = app.getName();
    boolean nameChanged = request.name() != null && !request.name().equals(oldName);
    if (statusChanged) {
      app.setStatus(request.status());
    }
    if (nameChanged) {
      app.setName(request.name());
      UniqueConstraints.saveAndFlush(applications, app, APPLICATION_NAME_UNIQUE, APPLICATION_NAME_TAKEN);
    } else if (statusChanged) {
      applications.saveAndFlush(app);
    }
    if (statusChanged) {
      constraints.validate(actor);
      operationLogs.recordGlobalChange(actor, "修改应用状态", request.status(),
          OperationLogTarget.APPLICATION, app.getId(), app.getName());
    }
    if (nameChanged) {
      String detail = "名称从「" + oldName + "」改为「" + request.name() + "」";
      operationLogs.recordGlobalChange(
          actor, "修改应用", detail, OperationLogTarget.APPLICATION, app.getId(), app.getName());
    }
    return new ApplicationResult(app.getId(), app.getName(), app.getCode(), app.getStatus());
  }

  /**
   * 查询应用的权限树。
   *
   * @param actor 当前操作人，必须是总管理员
   * @param applicationId 应用 ID
   * @return 菜单及其下按钮
   * @throws ManagementFailure 应用不存在时为 NOT_FOUND
   */
  @Transactional(readOnly = true)
  @Override
  public ApplicationPermissionsResult permissionTree(SessionUser actor, long applicationId) {
    actor.requireTotalAdmin();
    BusinessApplication app = requireApplication(applicationId);
    List<Permission> entries = permissions.findByApplicationIdOrderByIdAsc(applicationId);
    ApplicationPermissionsResult tree = permissionTree(app, entries);
    PermissionResult login = entries.stream().filter(entry -> Permission.LOGIN.equals(entry.getType()))
        .findFirst().map(this::view).orElse(null);
    return new ApplicationPermissionsResult(tree.applicationId(), tree.applicationName(), tree.menus(),
        app.getStatus(), login);
  }

  /**
   * 把应用的权限列表组装为两级树：菜单在第一级，按钮挂在其上级菜单下，保持传入顺序。
   *
   * @param app 应用
   * @param entries 应用下的全部权限
   * @return 权限树
   */
  static ApplicationPermissionsResult permissionTree(BusinessApplication app, List<Permission> entries) {
    Map<Long, List<PermissionRefResult>> buttons = new HashMap<>();
    Map<Long, Permission> byId = new HashMap<>();
    entries.forEach(entry -> byId.put(entry.getId(), entry));
    boolean appEnabled = com.rbac2.unified.infrastructure.persistence.entity.UserAccount.ACTIVE.equals(app.getStatus());
    for (Permission entry : entries) {
      if (entry.getParentId() != null) {
        buttons
            .computeIfAbsent(entry.getParentId(), key -> new ArrayList<>())
            .add(new PermissionRefResult(entry.getId(), entry.getName(), entry.getCode(), entry.getStatus(),
                appEnabled && "ACTIVE".equals(entry.getStatus()) && "ACTIVE".equals(byId.get(entry.getParentId()).getStatus())));
      }
    }
    List<MenuNodeResult> menus =
        entries.stream()
            .filter(entry -> Permission.MENU.equals(entry.getType()))
            .map(
                entry ->
                    new MenuNodeResult(
                        entry.getId(),
                        entry.getName(),
                        entry.getCode(),
                        buttons.getOrDefault(entry.getId(), List.of()), entry.getStatus(), appEnabled && "ACTIVE".equals(entry.getStatus())))
            .toList();
    return new ApplicationPermissionsResult(app.getId(), app.getName(), menus);
  }

  /**
   * 在应用下新增权限。
   *
   * <p>菜单不能有上级，按钮的上级必须是同一应用的菜单。在本系统（权限中心）新增的权限自动授予总管理员角色，
   * 保证总管理员始终能调用全部管理接口。
   *
   * @param actor 当前操作人，必须是总管理员
   * @param applicationId 应用 ID
   * @param request 权限资料和关联的 API
   * @return 新增的权限
   * @throws ManagementFailure 应用不存在为 NOT_FOUND，上级不合法或 API 不属于该应用为 INVALID_REQUEST，
   *     权限标识重复为 DUPLICATE
   */
  @Transactional
  @Override
  public PermissionResult createPermission(
      SessionUser actor, long applicationId, CreatePermissionCommand request) {
    actor.requireTotalAdmin();
    constraints.lockForChange();
    BusinessApplication app = requireApplication(applicationId);
    Long parentId = request.getParentId();
    if (Permission.MENU.equals(request.getType())) {
      if (parentId != null) {
        throw new ManagementFailure(INVALID_REQUEST, "菜单权限的上级必须为空。");
      }
    } else if (parentId == null
        || !permissions.existsByIdAndApplicationIdAndType(parentId, applicationId, Permission.MENU)) {
      throw new ManagementFailure(INVALID_REQUEST, "按钮权限的上级必须是同一应用的菜单。");
    }

    Permission permission = CloneFactory.copy(new Permission(), request);
    permission.setApplicationId(applicationId);
    UniqueConstraints.saveAndFlush(
        permissions, permission, PERMISSION_CODE_UNIQUE, PERMISSION_CODE_TAKEN);
    if (BusinessApplication.PERMISSION_CENTER.equals(app.getCode())) {
      RolePermission grant = new RolePermission();
      Role administrator = roles.findByRoleType(Role.TOTAL_ADMIN);
      grant.setRoleId(administrator.getId());
      grant.setPermissionId(permission.getId());
      grants.save(grant);
      integrity.signRole(administrator);
    }
    apis.replaceLinks(
        applicationId,
        permission.getId(),
        request.getApiIds() == null ? List.of() : request.getApiIds());
    operationLogs.recordGlobalChange(
        actor,
        "新增权限",
        "应用「" + app.getName() + "」，权限标识 " + permission.getCode(),
        OperationLogTarget.PERMISSION,
        permission.getId(),
        permission.getName());
    return view(permission);
  }

  /**
   * 部分修改权限的名称、标识或 API 关联；只有实际变化的项写入操作记录。
   *
   * @param actor 当前操作人，必须是总管理员
   * @param applicationId 应用 ID
   * @param permissionId 权限 ID
   * @param request 要修改的字段，至少一项
   * @return 修改后的权限
   * @throws ManagementFailure 应用或权限不存在为 NOT_FOUND，没有任何字段或 API 不合法为 INVALID_REQUEST，
   *     权限标识重复为 DUPLICATE
   */
  @Transactional
  @Override
  public PermissionResult updatePermission(
      SessionUser actor, long applicationId, long permissionId, UpdatePermissionCommand request) {
    actor.requireTotalAdmin();
    constraints.lockForChange();
    BusinessApplication app = requireApplication(applicationId);
    Permission permission =
        permissions
            .findByIdAndApplicationId(permissionId, applicationId)
            .orElseThrow(() -> new ManagementFailure(NOT_FOUND, "该应用下不存在此权限。"));
    if (request.getName() == null && request.getCode() == null && request.getApiIds() == null && request.getStatus() == null) {
      throw new ManagementFailure(INVALID_REQUEST, "请填写要修改的权限名称或标识。");
    }

    if (Permission.LOGIN.equals(permission.getType())
        && (request.getCode() != null || request.getApiIds() != null
            || request.getStatus() != null && BusinessApplication.PERMISSION_CENTER.equals(app.getCode())
                && !"ACTIVE".equals(request.getStatus()))) {
      throw new ManagementFailure(INVALID_REQUEST, "固定登录权限不允许修改编码、接口或受保护的状态。");
    }
    boolean statusChanged = request.getStatus() != null && !request.getStatus().equals(permission.getStatus());
    boolean nameChanged = request.getName() != null && !request.getName().equals(permission.getName());
    boolean codeChanged = request.getCode() != null && !request.getCode().equals(permission.getCode());
    List<String> changes = new ArrayList<>();
    if (request.getApiIds() != null) {
      apis.replaceLinks(applicationId, permissionId, request.getApiIds());
      changes.add("更新API关联");
    }
    if (nameChanged) {
      changes.add("名称从「" + permission.getName() + "」改为「" + request.getName() + "」");
      permission.setName(request.getName());
    }
    if (codeChanged) {
      changes.add("标识从 " + permission.getCode() + " 改为 " + request.getCode());
      permission.setCode(request.getCode());
      UniqueConstraints.saveAndFlush(
          permissions, permission, PERMISSION_CODE_UNIQUE, PERMISSION_CODE_TAKEN);
    }
    if (statusChanged) {
      permission.setStatus(request.getStatus());
      permissions.saveAndFlush(permission);
      constraints.validate(actor);
      changes.addFirst("状态改为 " + request.getStatus());
    }
    if (!changes.isEmpty()) {
      operationLogs.recordGlobalChange(
          actor,
          "修改权限",
          "应用「" + app.getName() + "」，" + String.join("，", changes),
          OperationLogTarget.PERMISSION,
          permission.getId(),
          permission.getName());
    }
    return view(permission);
  }

  /**
   * 查询权限详情及关联的 API。
   *
   * @param actor 当前操作人，必须是总管理员
   * @param app 应用 ID
   * @param id 权限 ID
   * @return 权限详情
   * @throws ManagementFailure 权限不存在或不属于该应用时为 NOT_FOUND
   */
  @Transactional(readOnly = true)
  @Override
  public PermissionResult getPermission(SessionUser actor, long app, long id) {
    actor.requireTotalAdmin();
    return view(
        permissions
            .findByIdAndApplicationId(id, app)
            .orElseThrow(() -> new ManagementFailure(NOT_FOUND, "权限不存在。")));
  }

  /** 按 ID 查找应用，不存在时抛出 NOT_FOUND。 */
  private BusinessApplication requireApplication(long id) {
    return applications
        .findById(id)
        .orElseThrow(() -> new ManagementFailure(NOT_FOUND, "应用不存在。"));
  }

  /** 组装权限响应，附带关联的 API。 */
  private PermissionResult view(Permission permission) {
    return new PermissionResult(
        permission.getId(),
        permission.getApplicationId(),
        permission.getName(),
        permission.getCode(),
        permission.getType(),
        permission.getParentId(),
        apis.forPermission(permission.getId()), permission.getStatus(),
        effective.available(effective.load(), permission.getId()),
        Permission.LOGIN.equals(permission.getType()) ? com.rbac2.unified.service.port.permission.result.AuthorizationResult.Endpoint.login() : null);
  }
}
