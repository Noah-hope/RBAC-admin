package com.rbac2.unified.service.structured.auth;

import com.rbac2.unified.infrastructure.persistence.JpaAuthorizationGraph.Graph;
import com.rbac2.unified.service.port.auth.gateway.AuthorizationCache;
import com.rbac2.unified.infrastructure.persistence.entity.Api;
import com.rbac2.unified.infrastructure.persistence.entity.BusinessApplication;
import com.rbac2.unified.infrastructure.persistence.entity.Permission;
import com.rbac2.unified.infrastructure.persistence.entity.Role;
import com.rbac2.unified.infrastructure.persistence.mapper.ApiMapper;
import com.rbac2.unified.infrastructure.persistence.mapper.ApiPermissionMapper;
import com.rbac2.unified.infrastructure.persistence.mapper.ApplicationMapper;
import com.rbac2.unified.service.port.auth.PermissionCheckUseCase;
import com.rbac2.unified.service.port.auth.query.ApplicationAccessQuery;
import com.rbac2.unified.service.port.auth.result.CurrentUserResult;
import com.rbac2.unified.service.port.permission.result.MyApplicationPermissionsResult;
import com.rbac2.unified.service.port.permission.result.MyMenuResult;
import com.rbac2.unified.service.port.permission.result.MyPermissionRefResult;
import com.rbac2.unified.service.port.permission.result.MyPermissionsResult;
import com.rbac2.unified.service.port.role.result.RoleRefResult;
import com.rbac2.unified.service.port.shared.result.ApiCheckResult;
import com.rbac2.unified.service.port.shared.result.PermissionCheckResult;
import com.rbac2.unified.service.shared.ManagementFailure;
import com.rbac2.unified.service.shared.SessionUser;
import com.rbac2.unified.service.structured.permission.StructuredAuthorizationQueryService;
import com.rbac2.unified.service.structured.role.RolePermissionService;
import java.util.Comparator;
import java.util.List;
import java.util.Set;
import lombok.RequiredArgsConstructor;
import org.springframework.context.annotation.Profile;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Transactional;

/**
 * 权限检查：供业务系统查询当前用户的权限、校验权限编码和 API 调用权限，也守卫本系统的管理接口。
 */
@Service
@Profile("structured")
@RequiredArgsConstructor
public class StructuredPermissionCheckService implements PermissionCheckUseCase {

  /** 本系统中任何已登录用户都能调用的自助接口，不要求登记权限。 */
  private static final Set<String> SELF_SERVICE =
      Set.of(
          "getMyPermissions",
          "getMyApplicationAccess",
          "getRequestablePermissions",
          "listPermissionRequests",
          "createPermissionRequest",
          "getPermissionRequest",
          "withdrawPermissionRequest");

  private final ApplicationMapper applications;
  private final AuthorizationCache cache;
  private final StructuredAuthorizationQueryService authorization;

  private final RolePermissionService effective;

  private final ApiMapper apis;

  private final ApiPermissionMapper links;

  /**
   * 当前用户的业务角色和按应用组织的菜单、按钮权限，每项都列出来源角色。
   *
   * @param userId 用户 ID
   * @return 我的权限
   */
  @Transactional(readOnly = true)
  @Override
  public MyPermissionsResult mine(long userId) {
    RolePermissionService.UserPermissions user = effective.forUser(userId);
    Graph graph = user.graph();
    List<RoleRefResult> assigned =
        effective.references(
            graph,
            user.roleIds().stream()
                .filter(id -> Role.BUSINESS.equals(graph.roles().get(id).getRoleType()))
                .toList());
    List<MyApplicationPermissionsResult> trees =
        graph.applications().values().stream()
            .sorted(Comparator.comparing(a -> a.getId()))
            .map(
                app -> {
                  List<MyMenuResult> menus =
                      user.sources().keySet().stream()
                          .map(graph.permissions()::get)
                          .filter(
                              p ->
                                  p.getApplicationId().equals(app.getId())
                                      && Permission.MENU.equals(p.getType()))
                          .map(
                              menu ->
                                  new MyMenuResult(
                                      menu.getId(),
                                      menu.getName(),
                                      menu.getCode(),
                                      effective.references(graph, user.sources().get(menu.getId())),
                                      user.sources().keySet().stream()
                                          .map(graph.permissions()::get)
                                          .filter(button -> menu.getId().equals(button.getParentId()))
                                          .map(
                                              button ->
                                                  new MyPermissionRefResult(
                                                      button.getId(),
                                                      button.getName(),
                                                      button.getCode(),
                                                      effective.references(
                                                          graph, user.sources().get(button.getId()))))
                                          .toList()))
                          .toList();
                  return new MyApplicationPermissionsResult(app.getId(), app.getName(), app.getCode(), menus);
                })
            .toList();
    return new MyPermissionsResult(assigned, trees, authorization.mine(userId));
  }

  /**
   * 返回当前用户在目标应用中的角色和有效权限。启用映射时，角色码独立于权限计算。
   *
   * @param actor 当前操作人
   * @param code 应用编码
   * @return 当前用户信息
   * @throws ManagementFailure 应用不存在时为 NOT_FOUND
   */
  @Transactional(readOnly = true, isolation = Isolation.REPEATABLE_READ)
  @Override
  public CurrentUserResult current(SessionUser actor, String code) {
    BusinessApplication app = requireApplication(code);
    RolePermissionService.UserPermissions user = effective.forUser(actor.id());
    requireApplicationLogin(app, user);
    Graph graph = user.graph();
    List<String> granted = cache.read("current-permissions", GrantedCodes.class,
        () -> new GrantedCodes(user.sources().keySet().stream().map(graph.permissions()::get)
            .filter(permission -> permission.getApplicationId().equals(app.getId()))
            .map(Permission::getCode).distinct().toList()), actor.id(), app.getId()).codes();
    return new CurrentUserResult(
        Long.toString(actor.id()),
        currentRoles(app, user),
        granted,
        actor.name(),
        actor.username(),
        actor.id(),
        actor.departmentId(),
        actor.managementRole());
  }

  /** 当前应用的权限码快照，角色码继续按实时映射查询。 */
  public record GrantedCodes(List<String> codes) {}

  /** 映射模式识别直接及继承业务角色；原模式按目标应用的有效权限筛选直接角色。 */
  private List<String> currentRoles(
      BusinessApplication app, RolePermissionService.UserPermissions user) {
    Graph graph = user.graph();
    if (app.isRoleCodesEnabled()) {
      List<Long> businessRoles =
          effective.enabledAncestors(graph, user.roleIds()).stream()
              .filter(id -> Role.BUSINESS.equals(graph.roles().get(id).getRoleType()))
              .toList();
      return businessRoles.isEmpty()
          ? List.of()
          : applications.findRoleCodes(app.getId(), businessRoles);
    }
    return user.roleIds().stream()
        .filter(
            id ->
                effective.effectiveIds(graph, id).stream()
                    .anyMatch(
                        permission ->
                            graph.permissions().get(permission).getApplicationId().equals(app.getId())))
        .map(Object::toString)
        .toList();
  }

  /**
   * 判断用户在某应用中是否拥有指定权限编码。
   *
   * @param user 用户 ID
   * @param app 应用编码
   * @param code 权限编码
   * @return 检查结果
   * @throws ManagementFailure 应用不存在时为 NOT_FOUND
   */
  @Transactional(readOnly = true, isolation = Isolation.REPEATABLE_READ)
  @Override
  public PermissionCheckResult checkPermission(long user, String app, String code) {
    BusinessApplication application = requireApplication(app);
    RolePermissionService.UserPermissions granted = effective.forUser(user);
    if (!loginAllowed(application, granted)) {
      return new PermissionCheckResult(false);
    }
    return cache.read("permission", PermissionCheckResult.class,
        () -> new PermissionCheckResult(granted.sources().keySet().stream()
            .map(granted.graph().permissions()::get)
            .anyMatch(permission -> permission.getApplicationId().equals(application.getId())
                && permission.getCode().equals(code))), user, application.getId(), code);
  }

  /**
   * 判断用户能否调用某应用登记的 API：拥有任一关联权限即可调用。
   *
   * <p>本系统的自助接口对所有已登录用户开放，但仍要求 API 已登记。
   *
   * @param user 用户 ID
   * @param app 应用编码
   * @param operation API 的 operationId
   * @return 检查结果
   * @throws ManagementFailure 应用不存在或 API 未登记时为 NOT_FOUND
   */
  @Transactional(readOnly = true, isolation = Isolation.REPEATABLE_READ)
  @Override
  public ApiCheckResult checkApi(long user, String app, String operation) {
    BusinessApplication application = requireApplication(app);
    Api api = apis.findByApplicationIdAndOperationId(application.getId(), operation)
        .orElseThrow(() -> new ManagementFailure(ManagementFailure.Reason.NOT_FOUND, "API未登记。"));
    RolePermissionService.UserPermissions granted = effective.forUser(user);
    if (!loginAllowed(application, granted)) {
      return new ApiCheckResult(operation, false);
    }
    return cache.read("api", ApiCheckResult.class,
        () -> new ApiCheckResult(operation, allowsApi(application, api, granted)), user, application.getId(), api.getId());
  }

  /** 身份目录仅开放给目标应用中持有对应 API 有效权限的调用人。 */
  @Transactional(readOnly = true)
  public void requireIdentityDirectoryApi(long user, String app, String operationId) {
    BusinessApplication application = requireApplication(app);
    requireApplicationLogin(user, app);
    boolean allowed =
        apis.findByApplicationIdAndOperationId(application.getId(), operationId)
            .filter(api -> allowsApi(user, app, api))
            .isPresent();
    if (!allowed) {
      throw new ManagementFailure(ManagementFailure.Reason.FORBIDDEN, "没有该接口的调用权限。");
    }
  }

  /** 根据接口的关联权限判断授权，权限中心的自助接口沿用登录即用规则。 */
  private boolean allowsApi(long user, String app, Api api) {
    RolePermissionService.UserPermissions userPermissions = effective.forUser(user);
    BusinessApplication application = requireApplication(app);
    return loginAllowed(application, userPermissions) && allowsApi(application, api, userPermissions);
  }

  private boolean allowsApi(BusinessApplication application, Api api,
                            RolePermissionService.UserPermissions userPermissions) {
    if (BusinessApplication.PERMISSION_CENTER.equals(application.getCode())
        && (SELF_SERVICE.contains(api.getOperationId()) || "getMyApplicationAccess".equals(api.getOperationId()))) {
      return true;
    }
    Set<Long> permissionIds = userPermissions.sources().keySet();
    return links.findByApiId(api.getId()).stream()
        .anyMatch(link -> permissionIds.contains(link.getPermissionId()));
  }

  /**
   * 守卫本系统的管理接口：按请求方法和路径找到登记的 API，再检查调用权限。
   *
   * @param user 用户 ID
   * @param method HTTP 方法
   * @param path 路径模板
   * @throws ManagementFailure API 未登记或没有调用权限时为 FORBIDDEN
   */
  @Transactional(readOnly = true)
  @Override
  public void requireManagementApi(long user, String method, String path) {
    BusinessApplication app = requireApplication(BusinessApplication.PERMISSION_CENTER);
    Api api =
        apis.findByApplicationIdAndHttpMethodAndPath(app.getId(), method, path)
            .orElseThrow(
                () -> new ManagementFailure(ManagementFailure.Reason.FORBIDDEN, "管理API未登记。"));

    if (!allowsApi(user, app.getCode(), api)) {
      throw new ManagementFailure(ManagementFailure.Reason.FORBIDDEN, "没有该接口的调用权限。");
    }
  }

  /** 在签发令牌与读取当前身份时检查目标应用当前的登录资格。 */
  public void requireApplicationLogin(long userId, String appCode) {
    BusinessApplication app = requireApplication(appCode);
    requireApplicationLogin(app, effective.forUser(userId));
  }

  /** 应用停用与未授权分别返回契约规定的错误码。 */
  private void requireApplicationLogin(BusinessApplication app, RolePermissionService.UserPermissions user) {
    if (!"ACTIVE".equals(app.getStatus())) {
      throw new ManagementFailure(ManagementFailure.Reason.APPLICATION_DISABLED, "目标应用已停用。");
    }
    if (!loginAllowed(app, user)) {
      throw new ManagementFailure(ManagementFailure.Reason.APPLICATION_LOGIN_FORBIDDEN, "当前账号没有该应用的登录权。");
    }
  }

  /** 通过实际有效角色权限检查任何应用的固定登录权。 */
  public boolean loginAllowed(BusinessApplication app, RolePermissionService.UserPermissions user) {
    if (!"ACTIVE".equals(app.getStatus())) {
      return false;
    }
    return user.sources().keySet().stream().map(user.graph().permissions()::get)
        .anyMatch(permission -> permission.getApplicationId().equals(app.getId())
            && Permission.LOGIN_CODE.equals(permission.getCode()));
  }

  /** 分别返回登录资格和指定接口的授权结果。 */
  @Override
  @Transactional(readOnly = true)
  public com.rbac2.unified.service.port.permission.result.AuthorizationResult.Access applicationAccess(long userId, ApplicationAccessQuery query) {
    String code = query.applicationCode();
    String operationId = query.operationId();
    int page = query.page();
    int pageSize = query.pageSize();
    BusinessApplication app = requireApplication(code);
    RolePermissionService.UserPermissions user = effective.forUser(userId);
    boolean allowed = loginAllowed(app, user);
    if (operationId != null) {
      Api api = apis.findByApplicationIdAndOperationId(app.getId(), operationId)
          .orElseThrow(() -> new ManagementFailure(ManagementFailure.Reason.NOT_FOUND, "API未登记。"));
      return new com.rbac2.unified.service.port.permission.result.AuthorizationResult.Access(code, allowed, null, operationId,
          allowed && allowsApi(app, api, user));
    }
    org.springframework.data.domain.Page<com.rbac2.unified.service.port.permission.result.AuthorizationResult.ApiOption> options =
        apis.search(app.getId(), "", org.springframework.data.domain.PageRequest.of(page - 1, pageSize))
            .map(api -> new com.rbac2.unified.service.port.permission.result.AuthorizationResult.ApiOption(api.getOperationId(), api.getHttpMethod()));
    return new com.rbac2.unified.service.port.permission.result.AuthorizationResult.Access(code, allowed,
        new com.rbac2.unified.service.port.shared.result.PageResult<>(options.getContent(), page, pageSize, options.getTotalElements()),
        null, null);
  }

  /** 按编码查找应用，不存在时抛出 NOT_FOUND。 */
  private BusinessApplication requireApplication(String code) {
    return applications
        .findByCode(code)
        .orElseThrow(() -> new ManagementFailure(ManagementFailure.Reason.NOT_FOUND, "应用不存在。"));
  }
}
