package com.rbac2.unified.service.ddd.application.auth;

import static com.rbac2.unified.service.ddd.domain.shared.DomainException.Reason.FORBIDDEN;
import static com.rbac2.unified.service.ddd.domain.shared.DomainException.Reason.NOT_FOUND;

import com.rbac2.unified.service.ddd.domain.app.BusinessApplication;
import com.rbac2.unified.service.ddd.domain.app.BusinessApplicationRepository;
import com.rbac2.unified.service.ddd.domain.auth.ApplicationAdmission;
import com.rbac2.unified.service.ddd.domain.permission.ManagementApi;
import com.rbac2.unified.service.ddd.domain.permission.ManagementApiRepository;
import com.rbac2.unified.service.ddd.domain.permission.PermissionCatalog;
import com.rbac2.unified.service.ddd.domain.permission.PermissionRepository;
import com.rbac2.unified.service.ddd.domain.role.RoleHierarchy;
import com.rbac2.unified.service.ddd.domain.role.RoleRepository;
import com.rbac2.unified.service.ddd.domain.shared.DomainException;
import com.rbac2.unified.service.ddd.domain.user.User;
import com.rbac2.unified.service.ddd.domain.user.UserRepository;
import com.rbac2.unified.service.port.auth.gateway.AuthorizationCache;
import com.rbac2.unified.service.port.auth.gateway.TokenVerifier;
import com.rbac2.unified.service.port.auth.gateway.VerifiedToken;
import com.rbac2.unified.service.port.auth.result.CurrentUserResult;
import com.rbac2.unified.service.port.shared.result.ApiCheckResult;
import com.rbac2.unified.service.port.shared.result.PermissionCheckResult;
import com.rbac2.unified.service.shared.PermissionCodes;
import java.util.List;
import java.util.Set;
import lombok.RequiredArgsConstructor;
import org.springframework.context.annotation.Profile;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Transactional;

/**
 * 应用服务：身份认证与权限检查。
 *
 * <p>认证每个受保护请求的令牌；为权限中心自身的管理接口检查令牌受众和接口权限；
 * 为接入系统提供当前用户信息、菜单按钮权限检查和接口权限检查。
 * 每次都重新计算用户的继承有效权限，因此角色或继承关系修改后，下一次权限检查立即生效。
 */
@Service
@Profile("ddd")
@RequiredArgsConstructor
public class AccessApplicationService {

  private final TokenVerifier tokens;
  private final SessionStore sessions;
  private final UserRepository users;
  private final RoleRepository roles;
  private final PermissionRepository permissions;
  private final BusinessApplicationRepository applications;
  private final ManagementApiRepository apis;
  private final ApplicationRoleCodeReader roleCodes;
  private final AuthorizationCache cache;

  /**
   * 认证令牌，得到当前操作者和令牌适用的应用。
   *
   * <p>令牌签名有效、会话未失效、账号可用且令牌主体与会话用户一致才算认证通过。
   *
   * @param token 请求携带的 Bearer 令牌
   * @return 认证通过的登录会话
   * @throws AuthenticationFailure 任一条件不满足时
   */
  @Transactional(readOnly = true)
  public AuthenticatedSession authenticate(String token) {
    VerifiedToken verified = tokens.verify(token);
    Long userId = sessions.findActiveUserId(token).orElseThrow(AuthenticationFailure::new);
    User user =
        users.findById(userId).filter(User::isActive).orElseThrow(AuthenticationFailure::new);
    if (!Long.toString(user.getId()).equals(verified.subject())) throw new AuthenticationFailure();
    return new AuthenticatedSession(
        new Operator(
            user.getId(),
            user.getUsername(),
            user.getName(),
            user.getDepartmentId(),
            user.managementRole(roles.loadHierarchy())),
        verified.audience());
  }

  /**
   * 检查已认证的用户能否调用权限中心的指定管理接口。
   *
   * <p>令牌必须适用于权限中心；管理接口必须已登记，且是自助接口或用户的继承有效权限覆盖该接口。
   *
   * @param userId 已认证的用户 ID
   * @param method HTTP 方法
   * @param route Spring MVC 匹配到的路由模板，例如 /api/v1/roles/{roleId}
   * @throws DomainException 接口未登记或没有权限时为 FORBIDDEN
   */
  @Transactional(readOnly = true)
  public void requireManagementApi(long userId, String method, String route) {
    BusinessApplication center = requireApplication(BusinessApplication.PERMISSION_CENTER);
    ManagementApi api =
        apis.findByRoute(center.getCode(), method, route)
            .orElseThrow(() -> new DomainException(FORBIDDEN, "管理API未登记。"));
    if (!allowsApi(userId, center, api)) {
      throw new DomainException(FORBIDDEN, "没有该接口的调用权限。");
    }
  }

  /**
   * 当前用户在目标应用中的身份、角色和有效权限编码。应用角色码独立于权限计算。
   *
   * @param operator 已认证的操作者
   * @param applicationCode 已校验的目标应用编码
   * @return 当前用户信息
   */
  @Transactional(readOnly = true, isolation = Isolation.REPEATABLE_READ)
  public CurrentUserResult currentUser(Operator operator, String applicationCode) {
    BusinessApplication application =
        requireApplication(applicationCode);
    User user = requireUser(operator.id());
    RoleHierarchy hierarchy = roles.loadHierarchy();
    PermissionCatalog catalog = permissions.loadCatalog();
    Set<Long> grants = user.effectivePermissionIds(hierarchy);
    ApplicationAdmission.require(application, catalog, grants);
    List<String> currentRoles =
        application.isRoleCodesEnabled()
            ? roleCodes.findCodes(application.getId(), user.effectiveBusinessRoleIds(hierarchy))
            : user.rolesGrantingPermissionsIn(application.getId(), hierarchy, catalog).stream()
                .map(String::valueOf)
                .toList();
    return new CurrentUserResult(
        Long.toString(operator.id()),
        currentRoles,
        cache.read("ddd:current", PermissionCodes.class, () -> new PermissionCodes(catalog.codesIn(application.getId(), grants)),
            user.getId(), application.getId()).values(),
        operator.name(),
        operator.username(),
        operator.id(),
        operator.departmentId(),
        operator.managementRole().name());
  }

  /**
   * 检查当前用户在目标应用中是否拥有指定的菜单或按钮权限，包含继承得到的权限。
   *
   * @param userId 已认证的用户 ID
   * @param applicationCode 已校验的目标应用编码
   * @param permissionCode 权限编码
   * @return 检查结果
   */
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

  /**
   * 检查当前用户能否调用目标应用中登记的接口。
   *
   * @param userId 已认证的用户 ID
   * @param applicationCode 已校验的目标应用编码
   * @param operationId 接口的操作标识
   * @return 检查结果
   * @throws DomainException 接口未登记时为 NOT_FOUND
   */
  @Transactional(readOnly = true, isolation = Isolation.REPEATABLE_READ)
  public ApiCheckResult checkApi(
      long userId, String applicationCode, String operationId) {
    BusinessApplication application =
        requireApplication(applicationCode);
    ManagementApi api =
        apis.findByOperationId(application.getCode(), operationId)
            .orElseThrow(() -> new DomainException(NOT_FOUND, "API未登记。"));
    PermissionCatalog catalog = permissions.loadCatalog();
    Set<Long> grants = requireUser(userId).effectivePermissionIds(roles.loadHierarchy());
    if (!ApplicationAdmission.allows(application, catalog, grants)) {
      return new ApiCheckResult(operationId, false);
    }
    return cache.read("ddd:api", ApiCheckResult.class,
        () -> new ApiCheckResult(operationId, api.allows(catalog.activeIds(grants))),
        userId, application.getId(), operationId);
  }

  /** 身份目录仅开放给目标应用中持有对应 API 有效权限的调用人。 */
  @Transactional(readOnly = true)
  public void requireIdentityDirectoryApi(
      long userId, String applicationCode, String operationId) {
    BusinessApplication application =
        requireApplication(applicationCode);
    boolean allowed =
        apis.findByOperationId(application.getCode(), operationId)
            .filter(api -> allowsApi(userId, application, api))
            .isPresent();
    if (!allowed) {
      throw new DomainException(FORBIDDEN, "没有该接口的调用权限。");
    }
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
        .orElseThrow(() -> new DomainException(NOT_FOUND, "应用不存在。"));
  }

  /** 重新读取当前操作者的用户聚合，用于计算有效权限。 */
  private User requireUser(long userId) {
    return users.findById(userId).orElseThrow(AuthenticationFailure::new);
  }
}
