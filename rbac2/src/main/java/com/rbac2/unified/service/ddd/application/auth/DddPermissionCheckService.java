package com.rbac2.unified.service.ddd.application.auth;

import static com.rbac2.unified.service.shared.ManagementFailure.Reason.FORBIDDEN;
import static com.rbac2.unified.service.shared.ManagementFailure.Reason.NOT_FOUND;

import com.rbac2.unified.service.ddd.application.role.RoleResultMapper;
import com.rbac2.unified.service.ddd.domain.model.Api;
import com.rbac2.unified.service.ddd.domain.model.ApplicationAdmission;
import com.rbac2.unified.service.ddd.domain.model.BusinessApplication;
import com.rbac2.unified.service.ddd.domain.model.ManagementApi;
import com.rbac2.unified.service.ddd.domain.model.Permission;
import com.rbac2.unified.service.ddd.domain.model.PermissionCatalog;
import com.rbac2.unified.service.ddd.domain.model.PermissionDefinition;
import com.rbac2.unified.service.ddd.domain.model.RoleHierarchy;
import com.rbac2.unified.service.ddd.domain.model.User;
import com.rbac2.unified.service.ddd.domain.repository.ApiRepository;
import com.rbac2.unified.service.ddd.domain.repository.ApplicationRoleCodeReader;
import com.rbac2.unified.service.ddd.domain.repository.BusinessApplicationRepository;
import com.rbac2.unified.service.ddd.domain.repository.ManagementApiRepository;
import com.rbac2.unified.service.ddd.domain.repository.PermissionRepository;
import com.rbac2.unified.service.ddd.domain.repository.RoleRepository;
import com.rbac2.unified.service.ddd.domain.repository.UserRepository;
import com.rbac2.unified.service.port.auth.PermissionCheckUseCase;
import com.rbac2.unified.service.port.auth.gateway.AuthorizationCache;
import com.rbac2.unified.service.port.auth.query.ApplicationAccessQuery;
import com.rbac2.unified.service.port.auth.result.ApplicationAccessResult;
import com.rbac2.unified.service.port.auth.result.ApplicationAccessResult.ApiOption;
import com.rbac2.unified.service.port.auth.result.CurrentUserResult;
import com.rbac2.unified.service.port.permission.result.MyApplicationPermissionsResult;
import com.rbac2.unified.service.port.permission.result.MyMenuResult;
import com.rbac2.unified.service.port.permission.result.MyPermissionRefResult;
import com.rbac2.unified.service.port.permission.result.MyPermissionsResult;
import com.rbac2.unified.service.port.shared.result.ApiCheckResult;
import com.rbac2.unified.service.port.shared.result.PageResult;
import com.rbac2.unified.service.port.shared.result.PermissionCheckResult;
import com.rbac2.unified.service.shared.AuthenticationFailure;
import com.rbac2.unified.service.shared.ManagementFailure;
import com.rbac2.unified.service.shared.PermissionCodes;
import com.rbac2.unified.service.shared.SessionUser;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import lombok.RequiredArgsConstructor;
import org.springframework.context.annotation.Profile;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Transactional;

/**
 * 查询本人权限并检查应用与接口的访问资格。
 *
 * <p>为权限中心检查已登记的管理接口权限，
 * 为接入系统提供当前用户信息、菜单按钮权限检查和接口权限检查。
 * 每次都重新计算用户的继承有效权限，因此角色或继承关系修改后，下一次权限检查立即生效。
 */
@Service
@Profile("ddd")
@RequiredArgsConstructor
public class DddPermissionCheckService implements PermissionCheckUseCase {

  private final ApiRepository directory;
  private final RoleResultMapper roleMapper;
  private final UserRepository users;
  private final RoleRepository roles;
  private final PermissionRepository permissions;
  private final BusinessApplicationRepository applications;
  private final ManagementApiRepository apis;
  private final ApplicationRoleCodeReader roleCodes;
  private final AuthorizationCache cache;

  /**
   * 检查已认证的用户能否调用权限中心的指定管理接口。
   *
   * <p>令牌必须适用于权限中心；管理接口必须已登记，且是自助接口或用户的继承有效权限覆盖该接口。
   */
  @Override
  @Transactional(readOnly = true)
  public void requireManagementApi(long userId, String method, String route) {
    BusinessApplication center = requireApplication(BusinessApplication.PERMISSION_CENTER);
    ManagementApi api =
        apis.findByRoute(center.getCode(), method, route)
            .orElseThrow(() -> new ManagementFailure(FORBIDDEN, "管理API未登记。"));
    if (!allowsApi(userId, center, api)) {
      throw new ManagementFailure(FORBIDDEN, "没有该接口的调用权限。");
    }
  }

  /** 当前用户在目标应用中的身份、角色和有效权限编码。应用角色码独立于权限计算。 */
  @Override
  @Transactional(readOnly = true, isolation = Isolation.REPEATABLE_READ)
  public CurrentUserResult current(SessionUser actor, String applicationCode) {
    BusinessApplication application =
        requireApplication(applicationCode);
    User user = requireUser(actor.id());
    RoleHierarchy hierarchy = roles.loadHierarchy();
    PermissionCatalog catalog = permissions.loadCatalog();
    Set<Long> grants = user.effectivePermissionIds(hierarchy);
    ApplicationAdmission.require(application, catalog, grants);
    List<String> currentRoles =
        application.isRoleCodesEnabled()
            ? roleCodes.findCodes(application.getId(), user.effectiveBusinessRoleIds(hierarchy))
            : user.contributingRoleIds(application.getId(), hierarchy, catalog);
    return new CurrentUserResult(
        Long.toString(actor.id()),
        currentRoles,
        cache.read("ddd:current", PermissionCodes.class, () -> new PermissionCodes(catalog.codesIn(application.getId(), grants)),
            user.getId(), application.getId()).values(),
        actor.name(),
        actor.username(),
        actor.id(),
        actor.departmentId(),
        actor.managementRole());
  }

  /** 检查当前用户在目标应用中是否拥有指定的菜单或按钮权限，包含继承得到的权限。 */
  @Override
  @Transactional(readOnly = true, isolation = Isolation.REPEATABLE_READ)
  public PermissionCheckResult checkPermission(
      long userId, String applicationCode, String permissionCode) {
    BusinessApplication application =
        requireApplication(applicationCode);
    PermissionCatalog catalog = permissions.loadCatalog();
    Set<Long> grants = requireUser(userId).effectivePermissionIds(roles.loadHierarchy());
    if (!ApplicationAdmission.allows(application, catalog, grants)) {
      return new PermissionCheckResult(false);
    }
    return cache.read("ddd:permission", PermissionCheckResult.class,
        () -> new PermissionCheckResult(catalog.codesIn(application.getId(), grants).contains(permissionCode)),
        userId, application.getId(), permissionCode);
  }

  /** 检查当前用户能否调用目标应用中登记的接口。 */
  @Override
  @Transactional(readOnly = true, isolation = Isolation.REPEATABLE_READ)
  public ApiCheckResult checkApi(
      long userId, String applicationCode, String operationId) {
    BusinessApplication application =
        requireApplication(applicationCode);
    ManagementApi api =
        apis.findByOperationId(application.getCode(), operationId)
            .orElseThrow(() -> new ManagementFailure(NOT_FOUND, "API未登记。"));
    PermissionCatalog catalog = permissions.loadCatalog();
    Set<Long> grants = requireUser(userId).effectivePermissionIds(roles.loadHierarchy());
    if (!ApplicationAdmission.allows(application, catalog, grants)) {
      return new ApiCheckResult(operationId, false);
    }
    return cache.read("ddd:api", ApiCheckResult.class,
        () -> new ApiCheckResult(operationId, api.allows(catalog.activeIds(grants))),
        userId, application.getId(), operationId);
  }

  /** 使用包含角色继承的有效权限执行 API 授权规则。 */
  private boolean allowsApi(long userId, BusinessApplication application, ManagementApi api) {
    PermissionCatalog catalog = permissions.loadCatalog();
    Set<Long> grants = requireUser(userId).effectivePermissionIds(roles.loadHierarchy());
    ApplicationAdmission.require(application, catalog, grants);
    return api.allows(catalog.activeIds(grants));
  }

  /** 按编码取已登记的应用，不存在时为 NOT_FOUND。 */
  private BusinessApplication requireApplication(String code) {
    return applications
        .findByCode(code)
        .orElseThrow(() -> new ManagementFailure(NOT_FOUND, "应用不存在。"));
  }

  /** 重新读取当前操作者的用户聚合，用于计算有效权限。 */
  private User requireUser(long userId) {
    return users.findById(userId).orElseThrow(() -> new AuthenticationFailure(AuthenticationFailure.Reason.UNAUTHENTICATED));
  }

  /** 在同一只读事务中组装权限目录和授权来源。 */
  @Override
  @Transactional(readOnly = true)
  public MyPermissionsResult mine(long userId) {
    User user = requireUser(userId);
    RoleHierarchy hierarchy = roles.loadHierarchy();
    PermissionCatalog catalog = permissions.loadCatalog();
    Map<Long, Set<Long>> sources = user.permissionSources(hierarchy);
    List<BusinessApplication> allApps = applications.findAll();
    RoleHierarchy.Authorization authorization = hierarchy.userAuthorization(user, catalog, allApps, false);
    Map<Long, List<PermissionDefinition>> definitionsByApp = new HashMap<>();
    Map<Long, List<Api>> apisByApp = new HashMap<>();
    for (RoleHierarchy.ApplicationGrants group : authorization.applications()) {
      long appId = group.application().getId();
      definitionsByApp.put(appId, permissions.findByApplication(appId));
      apisByApp.put(appId, directory.findByApplication(appId));
    }
    List<MyApplicationPermissionsResult> trees = allApps.stream()
        .map(application -> tree(application, sources, hierarchy, catalog)).toList();
    return new MyPermissionsResult(RoleResultMapper.refs(hierarchy, user.businessRoleIds(hierarchy)),
        trees, roleMapper.toAuthorizationResult(hierarchy, authorization, definitionsByApp, apisByApp));
  }

  /** 预览应用登录资格和接口权限。 */
  @Override
  @Transactional(readOnly = true)
  public ApplicationAccessResult applicationAccess(long userId, ApplicationAccessQuery query) {
    String code = query.applicationCode();
    String operationId = query.operationId();
    User user = users.findById(userId).orElseThrow(() ->
        new ManagementFailure(ManagementFailure.Reason.NOT_FOUND, "用户不存在。"));
    BusinessApplication app = applications.findByCode(code).orElseThrow(() ->
        new ManagementFailure(ManagementFailure.Reason.NOT_FOUND, "应用不存在。"));
    PermissionCatalog catalog = permissions.loadCatalog();
    Set<Long> granted = catalog.activeIds(user.effectivePermissionIds(roles.loadHierarchy()));
    boolean canLogin = ApplicationAdmission.allows(app, catalog, granted);
    if (operationId != null) {
      boolean allowed = apis.findByOperationId(code, operationId)
          .map(api -> api.allows(granted)).orElseThrow(() ->
              new ManagementFailure(ManagementFailure.Reason.NOT_FOUND, "API未登记。"));
      return new ApplicationAccessResult(code, canLogin, null, operationId, canLogin && allowed);
    }
    int page = query.page();
    int pageSize = query.pageSize();
    List<Api> entries = directory.findByApplication(app.getId());
    return new ApplicationAccessResult(code, canLogin, new PageResult<>(entries.stream().skip((long) (page - 1) * pageSize)
        .limit(pageSize).map(api -> new ApiOption(api.getOperationId(), api.getHttpMethod())).toList(),
        page, pageSize, entries.size()), null, null);
  }

  /** 按应用组织可见菜单、按钮及其来源角色。 */
  private static MyApplicationPermissionsResult tree(
      BusinessApplication application,
      Map<Long, Set<Long>> sources,
      RoleHierarchy hierarchy,
      PermissionCatalog catalog) {
    List<MyMenuResult> menus =
        catalog.menusIn(application.getId(), sources.keySet()).stream()
            .map(
                menu ->
                    new MyMenuResult(
                        menu.id(),
                        menu.name(),
                        menu.code(),
                        RoleResultMapper.refs(hierarchy, sources.get(menu.id())),
                        catalog.buttonsOf(menu.id(), sources.keySet()).stream()
                            .map(button -> button(button, sources, hierarchy))
                            .toList()))
            .toList();
    return new MyApplicationPermissionsResult(
        application.getId(), application.getName(), application.getCode(), menus);
  }

  /** 组装已获按钮及其来源角色。 */
  private static MyPermissionRefResult button(
      Permission button, Map<Long, Set<Long>> sources, RoleHierarchy hierarchy) {
    return new MyPermissionRefResult(
        button.id(),
        button.name(),
        button.code(),
        RoleResultMapper.refs(hierarchy, sources.get(button.id())));
  }
}
