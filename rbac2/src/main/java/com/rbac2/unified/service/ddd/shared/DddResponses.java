package com.rbac2.unified.service.ddd.shared;

import com.rbac2.unified.service.ddd.application.app.PermissionTreeResult;
import com.rbac2.unified.service.ddd.application.auth.AuthorizationDetails;
import com.rbac2.unified.service.ddd.application.auth.IdentityDirectoryReader.DepartmentUserResult;
import com.rbac2.unified.service.ddd.application.auth.IdentityDirectoryReader;
import com.rbac2.unified.service.port.api.result.ApiResult;
import com.rbac2.unified.service.port.app.result.ApplicationPermissionsResult;
import com.rbac2.unified.service.port.app.result.ApplicationResult;
import com.rbac2.unified.service.port.auth.result.ApplicationAccessResult;
import com.rbac2.unified.service.port.auth.result.CurrentUserResult;
import com.rbac2.unified.service.port.department.result.DepartmentNodeResult;
import com.rbac2.unified.service.port.department.result.DepartmentRefResult;
import com.rbac2.unified.service.port.department.result.DepartmentResult;
import com.rbac2.unified.service.port.department.result.DepartmentTreeResult;
import com.rbac2.unified.service.port.permission.result.AuthorizationResult;
import com.rbac2.unified.service.port.permission.result.CatalogApplicationResult;
import com.rbac2.unified.service.port.permission.result.MenuNodeResult;
import com.rbac2.unified.service.port.permission.result.MyApplicationPermissionsResult;
import com.rbac2.unified.service.port.permission.result.MyMenuResult;
import com.rbac2.unified.service.port.permission.result.MyPermissionRefResult;
import com.rbac2.unified.service.port.permission.result.MyPermissionsResult;
import com.rbac2.unified.service.port.permission.result.PermissionCatalogResult;
import com.rbac2.unified.service.port.permission.result.PermissionRefResult;
import com.rbac2.unified.service.port.permission.result.PermissionResult;
import com.rbac2.unified.service.port.request.result.ApprovalOptionResult;
import com.rbac2.unified.service.port.request.result.PermissionRequestResult;
import com.rbac2.unified.service.port.request.result.PermissionSummaryResult;
import com.rbac2.unified.service.port.request.result.RequestApplicationResult;
import com.rbac2.unified.service.port.request.result.RequestGroupResult;
import com.rbac2.unified.service.port.request.result.RequestInheritedRoleResult;
import com.rbac2.unified.service.port.request.result.RequestablePermissionsResult;
import com.rbac2.unified.service.port.request.result.RoleCreationDetailsResult;
import com.rbac2.unified.service.port.request.result.RoleCreationRequestResult;
import com.rbac2.unified.service.port.role.result.EffectivePermissionResult;
import com.rbac2.unified.service.port.role.result.RoleApplicationSummaryResult;
import com.rbac2.unified.service.port.role.result.RoleDetailsResult;
import com.rbac2.unified.service.port.role.result.RoleRefResult;
import com.rbac2.unified.service.port.role.result.RoleSummaryResult;
import com.rbac2.unified.service.port.shared.result.ApiCheckResult;
import com.rbac2.unified.service.port.shared.result.PageResult;
import com.rbac2.unified.service.port.shared.result.PermissionCheckResult;
import com.rbac2.unified.service.port.user.result.BatchRoleResult;
import com.rbac2.unified.service.port.user.result.IdentityDepartmentResult;
import com.rbac2.unified.service.port.user.result.IdentityDepartmentUserResult;
import com.rbac2.unified.service.port.user.result.IdentityUserResult;
import com.rbac2.unified.service.port.user.result.UserCreatedResult;
import com.rbac2.unified.service.port.user.result.UserResult;
import com.rbac2.unified.service.port.user.result.UserRoleResult;
import java.util.List;
import java.util.function.Function;

/** 将 DDD 用例结果映射为共用 HTTP 响应，不修改对外契约。 */
public final class DddResponses {

  private DddResponses() {}

  /** 转换授权角色、权限来源及接口分组。 */
  public static AuthorizationResult authorization(AuthorizationDetails result) {
    return new AuthorizationResult(result.roles().stream().map(role -> new AuthorizationResult.AssignedRole(
        role.id(), role.name(), role.direct(), role.inherited(), role.inheritanceEffective(), role.effective())).toList(),
        authorizationApps(result.applications()));
  }

  /** 转换按应用分组的权限和接口。 */
  public static List<AuthorizationResult.Application> authorizationApps(List<AuthorizationDetails.App> apps) {
    return apps.stream().map(app -> new AuthorizationResult.Application(app.id(), app.code(), app.name(),
        app.permissions().stream().map(grant -> new AuthorizationResult.Grant(grant.id(), grant.name(), grant.code(),
            grant.type(), grant.parentId(), grant.effective(), roleRefList(grant.direct()), roleRefList(grant.inherited()),
            grant.accountDefault(), grant.apis().stream().map(api ->
                new AuthorizationResult.Endpoint(api.kind(), api.operationId(), api.method(), api.path(), api.id())).toList()))
            .toList())).toList();
  }

  /** 转换应用资格和接口预览。 */
  public static ApplicationAccessResult access(AuthorizationDetails.Access result) {
    return new ApplicationAccessResult(result.code(), result.loginAllowed(), result.options() == null ? null
        : page(result.options(), option -> new ApplicationAccessResult.ApiOption(option.operationId(), option.method())),
        result.operationId(), result.apiAllowed());
  }

  /** 转换应用层结果为共用响应。 */
  public static ApiCheckResult apiCheck(com.rbac2.unified.service.ddd.application.auth.ApiCheckResult result) {
    return new ApiCheckResult(result.operationId(), result.allowed());
  }

  /** 转换应用层结果为共用响应。 */
  public static ApiResult api(com.rbac2.unified.service.ddd.application.app.ApiResult result) {
    return new ApiResult(
        result.id(),
        result.applicationId(),
        result.operationId(),
        result.httpMethod(),
        result.path(),
        result.permissionIds());
  }

  /** 转换应用层结果为共用响应。 */
  public static ApplicationPermissionsResult applicationPermissions(PermissionTreeResult result) {
    return new ApplicationPermissionsResult(
        result.applicationId(),
        result.applicationName(),
        result.menus().stream()
            .map(
                menu ->
                    new MenuNodeResult(
                        menu.id(),
                        menu.name(),
                        menu.code(),
                        menu.buttons().stream()
                            .map(button -> new PermissionRefResult(button.id(), button.name(), button.code()))
                            .toList()))
            .toList(), result.status(), result.loginPermission() == null ? null : permission(result.loginPermission()));
  }

  /** 转换应用层结果为共用响应。 */
  public static ApplicationResult application(com.rbac2.unified.service.ddd.application.app.ApplicationResult result) {
    return new ApplicationResult(result.id(), result.name(), result.code(), result.status());
  }

  /** 转换应用层结果为共用响应。 */
  public static ApprovalOptionResult approvalOption(com.rbac2.unified.service.ddd.application.request.ApprovalOptionResult result) {
    return new ApprovalOptionResult(
        roleDetails(result.role()), result.selectable(), result.extraPermissionIds());
  }

  /** 转换应用层结果为共用响应。 */
  public static BatchRoleResult batchRole(com.rbac2.unified.service.ddd.application.user.BatchRoleResult result) {
    return new BatchRoleResult(result.action(), result.affectedUsers());
  }

  /** 转换应用层结果为共用响应。 */
  public static CurrentUserResult currentUser(com.rbac2.unified.service.ddd.application.auth.CurrentUserResult result) {
    return new CurrentUserResult(
        result.subject(),
        result.roles(),
        result.permissions(),
        result.name(),
        result.no(),
        result.id(),
        result.departmentId(),
        result.managementRole());
  }

  /** 转换应用层结果为共用响应。 */
  public static DepartmentNodeResult departmentNode(com.rbac2.unified.service.ddd.application.department.DepartmentNodeResult result) {
    return new DepartmentNodeResult(
        result.id(),
        result.name(),
        result.parentId(),
        result.children().stream().map(DddResponses::departmentNode).toList());
  }

  /** 转换应用层结果为共用响应。 */
  public static DepartmentRefResult departmentRef(com.rbac2.unified.service.ddd.application.user.DepartmentRefResult result) {
    return new DepartmentRefResult(result.id(), result.name());
  }

  /** 转换应用层结果为共用响应。 */
  public static DepartmentTreeResult departmentTree(List<com.rbac2.unified.service.ddd.application.department.DepartmentNodeResult> roots) {
    return new DepartmentTreeResult(roots.stream().map(DddResponses::departmentNode).toList());
  }

  /** 转换应用层结果为共用响应。 */
  public static DepartmentResult department(com.rbac2.unified.service.ddd.application.department.DepartmentResult result) {
    return new DepartmentResult(result.id(), result.name(), result.parentId());
  }

  /** 转换应用层结果为共用响应。 */
  public static EffectivePermissionResult effectivePermission(com.rbac2.unified.service.ddd.application.role.EffectivePermissionResult result) {
    return new EffectivePermissionResult(
        result.id(),
        result.applicationId(),
        result.name(),
        result.code(),
        result.type(),
        result.parentId(),
        result.acquisition(),
        roleRefList(result.sourceRoles()));
  }

  /** 转换应用层结果为共用响应。 */
  public static IdentityDepartmentUserResult identityDepartmentUser(DepartmentUserResult row) {
    return new IdentityDepartmentUserResult(
        Long.toString(row.userId()), row.no(), row.name(), row.departmentId(), row.departmentName());
  }

  /** 转换应用层结果为共用响应。 */
  public static IdentityDepartmentResult identityDepartment(IdentityDirectoryReader.DepartmentResult row) {
    return new IdentityDepartmentResult(row.id(), Long.toString(row.id()), row.name(), row.parentId(), row.hasChildren());
  }

  /** 转换应用层结果为共用响应。 */
  public static IdentityUserResult identityUser(IdentityDirectoryReader.UserResult row) {
    return new IdentityUserResult(Long.toString(row.userId()), row.no(), row.name());
  }

  /** 转换应用层结果为共用响应。 */
  public static MyPermissionsResult myPermissions(com.rbac2.unified.service.ddd.application.auth.MyPermissionsResult result) {
    return new MyPermissionsResult(
        roleRefList(result.businessRoles()),
        result.applications().stream().map(DddResponses::myApplicationPermissions).toList());
  }

  /** 转换应用层结果为共用响应。 */
  private static MyApplicationPermissionsResult myApplicationPermissions(com.rbac2.unified.service.ddd.application.auth.MyPermissionsResult.Application app) {
    return new MyApplicationPermissionsResult(
        app.applicationId(),
        app.applicationName(),
        app.applicationCode(),
        app.menus().stream()
            .map(
                menu ->
                    new MyMenuResult(
                        menu.id(),
                        menu.name(),
                        menu.code(),
                        roleRefList(menu.sourceRoles()),
                        menu.buttons().stream()
                            .map(
                                button ->
                                    new MyPermissionRefResult(
                                        button.id(),
                                        button.name(),
                                        button.code(),
                                        roleRefList(button.sourceRoles())))
                            .toList()))
            .toList());
  }

  /** 转换应用层结果为共用响应。 */
  public static <R, T> PageResult<T> page(com.rbac2.unified.service.ddd.application.shared.PageResult<R> result, Function<R, T> mapper) {
    return new PageResult<>(
        result.items().stream().map(mapper).toList(),
        result.page(),
        result.pageSize(),
        result.total());
  }

  /** 转换应用层结果为共用响应。 */
  public static PermissionCatalogResult permissionCatalog(com.rbac2.unified.service.ddd.application.app.PermissionCatalogResult result) {
    return new PermissionCatalogResult(
        result.applications().stream()
            .map(
                app ->
                    new CatalogApplicationResult(
                        app.id(),
                        app.name(),
                        app.code(),
                        app.permissions().stream()
                            .map(
                                p ->
                                    new PermissionSummaryResult(
                                        p.id(),
                                        p.applicationId(),
                                        p.name(),
                                        p.code(),
                                        p.type(),
                                        p.parentId()))
                            .toList()))
            .toList());
  }

  /** 转换应用层结果为共用响应。 */
  public static PermissionCheckResult permissionCheck(com.rbac2.unified.service.ddd.application.auth.PermissionCheckResult result) {
    return new PermissionCheckResult(result.allowed());
  }

  /** 转换应用层结果为共用响应。 */
  public static PermissionRequestResult permissionRequest(com.rbac2.unified.service.ddd.application.request.PermissionRequestResult result) {
    return new PermissionRequestResult(
        result.id(),
        result.applicantUserId(),
        result.applicantName(),
        result.applicantDepartmentId(),
        permissionSummary(result.permission()),
        result.reason(),
        result.status(),
        result.reviewerUserId(),
        result.approvedRoleId(),
        result.createdAt(),
        result.reviewedAt(),
        result.approvalRoles() == null
            ? null
            : result.approvalRoles().stream().map(DddResponses::approvalOption).toList());
  }

  /** 转换应用层结果为共用响应。 */
  public static PermissionSummaryResult permissionSummary(com.rbac2.unified.service.ddd.application.request.PermissionSummaryResult result) {
    return new PermissionSummaryResult(
        result.id(),
        result.applicationId(),
        result.name(),
        result.code(),
        result.type(),
        result.parentId());
  }

  /** 转换应用层结果为共用响应。 */
  public static PermissionResult permission(com.rbac2.unified.service.ddd.application.app.PermissionResult result) {
    return new PermissionResult(
        result.id(),
        result.applicationId(),
        result.name(),
        result.code(),
        result.type(),
        result.parentId(),
        result.apis().stream().map(DddResponses::api).toList(), result.status(),
        result.available(), "LOGIN".equals(result.type()) ? AuthorizationResult.Endpoint.login() : null);
  }

  /** 转换应用层结果为共用响应。 */
  public static RequestablePermissionsResult requestablePermissions(com.rbac2.unified.service.ddd.application.request.RequestablePermissionsResult result) {
    return new RequestablePermissionsResult(
        result.applications().stream()
            .map(
                app ->
                    new RequestApplicationResult(
                        app.id(),
                        app.name(),
                        app.code(),
                        app.groups().stream()
                            .map(
                                group ->
                                    new RequestGroupResult(
                                        permissionSummary(group.menu()),
                                        group.permissions().stream()
                                            .map(DddResponses::permissionSummary)
                                            .toList()))
                            .toList()))
            .toList());
  }

  /** 转换应用层结果为共用响应。 */
  public static RoleApplicationSummaryResult roleApplicationSummary(com.rbac2.unified.service.ddd.application.role.RoleApplicationSummaryResult result) {
    return new RoleApplicationSummaryResult(
        result.applicationId(), result.applicationName(), result.permissionCount());
  }

  /** 转换应用层结果为共用响应。 */
  public static List<RoleApplicationSummaryResult> roleApplicationSummaryList(List<com.rbac2.unified.service.ddd.application.role.RoleApplicationSummaryResult> results) {
    return results.stream().map(DddResponses::roleApplicationSummary).toList();
  }

  /** 转换应用层结果为共用响应。 */
  public static RoleCreationDetailsResult roleCreationDetails(com.rbac2.unified.service.ddd.application.request.RoleCreationDetailsResult result) {
    return new RoleCreationDetailsResult(
        roleCreationRequest(result.request()),
        result.effectivePermissions() == null
            ? null
            : result.effectivePermissions().stream().map(DddResponses::effectivePermission).toList());
  }

  /** 转换应用层结果为共用响应。 */
  public static RoleCreationRequestResult roleCreationRequest(com.rbac2.unified.service.ddd.application.request.RoleCreationRequestResult result) {
    return new RoleCreationRequestResult(
        result.id(),
        result.applicantUserId(),
        result.applicantName(),
        result.name(),
        result.description(),
        result.permissionIds(),
        result.inheritedRoles().stream()
            .map(parent -> new RequestInheritedRoleResult(parent.id(), parent.name(), parent.exists()))
            .toList(),
        result.status(),
        result.reviewerUserId(),
        result.createdRoleId(),
        result.createdAt(),
        result.reviewedAt());
  }

  /** 转换应用层结果为共用响应。 */
  public static RoleDetailsResult roleDetails(com.rbac2.unified.service.ddd.application.role.RoleDetailsResult result) {
    return new RoleDetailsResult(
        result.id(),
        result.name(),
        result.description(),
        roleApplicationSummaryList(result.applications()),
        result.roleType(),
        roleRefList(result.inheritedRoles()),
        roleRefList(result.inheritedByRoles()),
        result.directPermissionCount(),
        result.effectivePermissionCount(),
        result.permissionIds(),
        result.effectivePermissions().stream().map(DddResponses::effectivePermission).toList(),
        result.assignedUserCount(), result.status(), List.of());
  }

  /** 转换应用层结果为共用响应。 */
  public static RoleRefResult roleRef(com.rbac2.unified.service.ddd.application.role.RoleRefResult result) {
    return new RoleRefResult(result.id(), result.name());
  }

  /** 转换应用层结果为共用响应。 */
  public static List<RoleRefResult> roleRefList(List<com.rbac2.unified.service.ddd.application.role.RoleRefResult> results) {
    return results.stream().map(DddResponses::roleRef).toList();
  }

  /** 转换应用层结果为共用响应。 */
  public static RoleSummaryResult roleSummary(com.rbac2.unified.service.ddd.application.role.RoleSummaryResult result) {
    return new RoleSummaryResult(
        result.id(),
        result.name(),
        result.description(),
        roleApplicationSummaryList(result.applications()),
        result.roleType(),
        roleRefList(result.inheritedRoles()),
        roleRefList(result.inheritedByRoles()),
        result.directPermissionCount(),
        result.effectivePermissionCount(), result.status());
  }

  /** 转换应用层结果为共用响应。 */
  public static UserCreatedResult userCreated(com.rbac2.unified.service.ddd.application.user.UserResult result) {
    return new UserCreatedResult(user(result));
  }

  /** 转换应用层结果为共用响应。 */
  public static UserRoleResult userRole(com.rbac2.unified.service.ddd.application.user.UserRoleResult result) {
    return new UserRoleResult(result.userId(), result.roleIds());
  }

  /** 转换应用层结果为共用响应。 */
  public static UserResult user(com.rbac2.unified.service.ddd.application.user.UserResult result) {
    return new UserResult(
        result.id(),
        result.username(),
        result.name(),
        departmentRef(result.department()),
        result.status().name(),
        result.departmentAdministrator(),
        roleRefList(result.businessRoles()), result.phone());
  }
}
