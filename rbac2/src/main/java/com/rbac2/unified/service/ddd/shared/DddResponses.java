package com.rbac2.unified.service.ddd.shared;

import com.rbac2.unified.service.ddd.application.app.PermissionTreeResult;
import com.rbac2.unified.service.ddd.application.auth.IdentityDirectoryReader.DepartmentUserResult;
import com.rbac2.unified.service.ddd.application.auth.IdentityDirectoryReader;
import com.rbac2.unified.service.port.app.result.ApplicationPermissionsResult;
import com.rbac2.unified.service.port.department.result.DepartmentNodeResult;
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
import com.rbac2.unified.service.port.permission.result.PermissionSummaryResult;
import com.rbac2.unified.service.port.request.result.ApprovalOptionResult;
import com.rbac2.unified.service.port.request.result.PermissionRequestResult;
import com.rbac2.unified.service.port.request.result.RequestApplicationResult;
import com.rbac2.unified.service.port.request.result.RequestGroupResult;
import com.rbac2.unified.service.port.request.result.RequestInheritedRoleResult;
import com.rbac2.unified.service.port.request.result.RequestablePermissionsResult;
import com.rbac2.unified.service.port.request.result.RoleCreationDetailsResult;
import com.rbac2.unified.service.port.request.result.RoleCreationRequestResult;
import com.rbac2.unified.service.port.role.result.RoleDetailsResult;
import com.rbac2.unified.service.port.shared.result.PageResult;
import com.rbac2.unified.service.port.user.result.IdentityDepartmentResult;
import com.rbac2.unified.service.port.user.result.IdentityDepartmentUserResult;
import com.rbac2.unified.service.port.user.result.IdentityUserResult;
import com.rbac2.unified.service.port.user.result.UserCreatedResult;
import com.rbac2.unified.service.port.user.result.UserResult;
import java.util.List;
import java.util.function.Function;

/** 将 DDD 用例结果映射为共用 HTTP 响应，不修改对外契约。 */
public final class DddResponses {

  private DddResponses() {}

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
  public static ApprovalOptionResult approvalOption(com.rbac2.unified.service.ddd.application.request.ApprovalOptionResult result) {
    return new ApprovalOptionResult(
        roleDetails(result.role()), result.selectable(), result.extraPermissionIds());
  }

  /** 转换应用层结果为共用响应。 */
  public static DepartmentTreeResult departmentTree(List<DepartmentNodeResult> roots) {
    return new DepartmentTreeResult(roots);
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
        result.businessRoles(),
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
                        menu.sourceRoles(),
                        menu.buttons().stream()
                            .map(
                                button ->
                                    new MyPermissionRefResult(
                                        button.id(),
                                        button.name(),
                                        button.code(),
                                        button.sourceRoles()))
                            .toList()))
            .toList());
  }

  /** 转换应用层结果为共用响应。 */
  public static <R, T> PageResult<T> page(PageResult<R> result, Function<R, T> mapper) {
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
  public static PermissionRequestResult permissionRequest(com.rbac2.unified.service.ddd.application.request.PermissionRequestResult result) {
    return new PermissionRequestResult(
        result.id(),
        result.applicantUserId(),
        result.applicantName(),
        result.applicantDepartmentId(),
        result.permission(),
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
  public static PermissionResult permission(com.rbac2.unified.service.ddd.application.app.PermissionResult result) {
    return new PermissionResult(
        result.id(),
        result.applicationId(),
        result.name(),
        result.code(),
        result.type(),
        result.parentId(),
        result.apis(), result.status(),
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
                                        group.menu(),
                                        group.permissions()))
                            .toList()))
            .toList());
  }

  /** 转换应用层结果为共用响应。 */
  public static RoleCreationDetailsResult roleCreationDetails(com.rbac2.unified.service.ddd.application.request.RoleCreationDetailsResult result) {
    return new RoleCreationDetailsResult(
        roleCreationRequest(result.request()),
        result.effectivePermissions());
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
        result.applications(),
        result.roleType(),
        result.inheritedRoles(),
        result.inheritedByRoles(),
        result.directPermissionCount(),
        result.effectivePermissionCount(),
        result.permissionIds(),
        result.effectivePermissions(),
        result.assignedUserCount(), result.status(), List.of());
  }

  /** 转换应用层结果为共用响应。 */
  public static UserCreatedResult userCreated(com.rbac2.unified.service.ddd.application.user.UserResult result) {
    return new UserCreatedResult(user(result));
  }

  /** 转换应用层结果为共用响应。 */
  public static UserResult user(com.rbac2.unified.service.ddd.application.user.UserResult result) {
    return new UserResult(
        result.id(),
        result.username(),
        result.name(),
        result.department(),
        result.status().name(),
        result.departmentAdministrator(),
        result.businessRoles(), result.phone());
  }
}
