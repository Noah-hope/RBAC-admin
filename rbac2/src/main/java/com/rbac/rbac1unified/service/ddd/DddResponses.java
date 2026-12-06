package com.rbac.rbac1unified.service.ddd;

import com.rbac.rbac1unified.service.ddd.application.app.ApiResult;
import com.rbac.rbac1unified.service.ddd.application.app.ApplicationResult;
import com.rbac.rbac1unified.service.ddd.application.app.PermissionCatalogResult;
import com.rbac.rbac1unified.service.ddd.application.app.PermissionResult;
import com.rbac.rbac1unified.service.ddd.application.app.PermissionTreeResult;
import com.rbac.rbac1unified.service.ddd.application.audit.OperationLogResult;
import com.rbac.rbac1unified.service.ddd.application.auth.ApiCheckResult;
import com.rbac.rbac1unified.service.ddd.application.auth.CurrentUserResult;
import com.rbac.rbac1unified.service.ddd.application.auth.IdentityDirectoryReader;
import com.rbac.rbac1unified.service.ddd.application.auth.IdentityDirectoryReader.DepartmentUserResult;
import com.rbac.rbac1unified.service.ddd.application.auth.LoginResult;
import com.rbac.rbac1unified.service.ddd.application.auth.MyPermissionsResult;
import com.rbac.rbac1unified.service.ddd.application.auth.PermissionCheckResult;
import com.rbac.rbac1unified.service.ddd.application.department.DepartmentNodeResult;
import com.rbac.rbac1unified.service.ddd.application.department.DepartmentResult;
import com.rbac.rbac1unified.service.ddd.application.request.ApprovalOptionResult;
import com.rbac.rbac1unified.service.ddd.application.request.PermissionRequestResult;
import com.rbac.rbac1unified.service.ddd.application.request.PermissionSummaryResult;
import com.rbac.rbac1unified.service.ddd.application.request.RequestablePermissionsResult;
import com.rbac.rbac1unified.service.ddd.application.request.RoleCreationDetailsResult;
import com.rbac.rbac1unified.service.ddd.application.request.RoleCreationRequestResult;
import com.rbac.rbac1unified.service.ddd.application.role.EffectivePermissionResult;
import com.rbac.rbac1unified.service.ddd.application.role.RoleApplicationSummaryResult;
import com.rbac.rbac1unified.service.ddd.application.role.RoleDetailsResult;
import com.rbac.rbac1unified.service.ddd.application.role.RoleRefResult;
import com.rbac.rbac1unified.service.ddd.application.role.RoleSummaryResult;
import com.rbac.rbac1unified.service.ddd.application.shared.PageResult;
import com.rbac.rbac1unified.service.ddd.application.user.BatchRoleResult;
import com.rbac.rbac1unified.service.ddd.application.user.DepartmentRefResult;
import com.rbac.rbac1unified.service.ddd.application.user.UserResult;
import com.rbac.rbac1unified.service.ddd.application.user.UserRoleResult;
import com.rbac.rbac1unified.vo.ApiCheckVO;
import com.rbac.rbac1unified.vo.AuthorizationVO;
import com.rbac.rbac1unified.service.ddd.application.auth.AuthorizationDetails;
import com.rbac.rbac1unified.vo.ApiVO;
import com.rbac.rbac1unified.vo.ApplicationPermissionsVO;
import com.rbac.rbac1unified.vo.ApplicationVO;
import com.rbac.rbac1unified.vo.ApprovalOptionVO;
import com.rbac.rbac1unified.vo.BatchRoleVO;
import com.rbac.rbac1unified.vo.CatalogApplicationVO;
import com.rbac.rbac1unified.vo.CurrentUserVO;
import com.rbac.rbac1unified.vo.DepartmentNodeVO;
import com.rbac.rbac1unified.vo.DepartmentRefVO;
import com.rbac.rbac1unified.vo.DepartmentTreeVO;
import com.rbac.rbac1unified.vo.DepartmentVO;
import com.rbac.rbac1unified.vo.EffectivePermissionVO;
import com.rbac.rbac1unified.vo.IdentityDepartmentUserVO;
import com.rbac.rbac1unified.vo.IdentityDepartmentVO;
import com.rbac.rbac1unified.vo.IdentityUserVO;
import com.rbac.rbac1unified.vo.LoginVO;
import com.rbac.rbac1unified.vo.MenuNodeVO;
import com.rbac.rbac1unified.vo.MyApplicationPermissionsVO;
import com.rbac.rbac1unified.vo.MyMenuVO;
import com.rbac.rbac1unified.vo.MyPermissionRefVO;
import com.rbac.rbac1unified.vo.MyPermissionsVO;
import com.rbac.rbac1unified.vo.OperationLogVO;
import com.rbac.rbac1unified.vo.PageVO;
import com.rbac.rbac1unified.vo.PermissionCatalogVO;
import com.rbac.rbac1unified.vo.PermissionCheckVO;
import com.rbac.rbac1unified.vo.PermissionRefVO;
import com.rbac.rbac1unified.vo.PermissionRequestVO;
import com.rbac.rbac1unified.vo.PermissionSummaryVO;
import com.rbac.rbac1unified.vo.PermissionVO;
import com.rbac.rbac1unified.vo.RequestApplicationVO;
import com.rbac.rbac1unified.vo.RequestInheritedRoleVO;
import com.rbac.rbac1unified.vo.RequestGroupVO;
import com.rbac.rbac1unified.vo.RequestablePermissionsVO;
import com.rbac.rbac1unified.vo.RoleApplicationSummaryVO;
import com.rbac.rbac1unified.vo.RoleCreationDetailsVO;
import com.rbac.rbac1unified.vo.RoleCreationRequestVO;
import com.rbac.rbac1unified.vo.RoleDetailsVO;
import com.rbac.rbac1unified.vo.RoleRefVO;
import com.rbac.rbac1unified.vo.RoleSummaryVO;
import com.rbac.rbac1unified.vo.UserCreatedVO;
import com.rbac.rbac1unified.vo.UserRoleVO;
import com.rbac.rbac1unified.vo.UserVO;
import java.util.List;
import java.util.function.Function;

/** 将 DDD 用例结果映射为共用 HTTP 响应，不修改对外契约。 */
final class DddResponses {

  private DddResponses() {}

  /** 转换授权角色、权限来源及接口分组。 */
  static AuthorizationVO authorization(AuthorizationDetails result) {
    return new AuthorizationVO(result.roles().stream().map(role -> new AuthorizationVO.AssignedRole(
        role.id(), role.name(), role.direct(), role.inherited(), role.inheritanceEffective(), role.effective())).toList(),
        authorizationApps(result.applications()));
  }

  /** 转换按应用分组的权限和接口。 */
  static List<AuthorizationVO.Application> authorizationApps(List<AuthorizationDetails.App> apps) {
    return apps.stream().map(app -> new AuthorizationVO.Application(app.id(), app.code(), app.name(),
        app.permissions().stream().map(grant -> new AuthorizationVO.Grant(grant.id(), grant.name(), grant.code(),
            grant.type(), grant.parentId(), grant.effective(), roleRefList(grant.direct()), roleRefList(grant.inherited()),
            grant.accountDefault(), grant.apis().stream().map(api ->
                new AuthorizationVO.Endpoint(api.kind(), api.operationId(), api.method(), api.path(), api.id())).toList()))
            .toList())).toList();
  }

  /** 转换应用资格和接口预览。 */
  static AuthorizationVO.Access access(AuthorizationDetails.Access result) {
    return new AuthorizationVO.Access(result.code(), result.loginAllowed(), result.options() == null ? null
        : page(result.options(), option -> new AuthorizationVO.ApiOption(option.operationId(), option.method())),
        result.operationId(), result.apiAllowed());
  }

  /** 转换应用层结果为共用响应。 */
  static ApiCheckVO apiCheck(ApiCheckResult result) {
    return new ApiCheckVO(result.operationId(), result.allowed());
  }

  /** 转换应用层结果为共用响应。 */
  static ApiVO api(ApiResult result) {
    return new ApiVO(
        result.id(),
        result.applicationId(),
        result.operationId(),
        result.httpMethod(),
        result.path(),
        result.permissionIds());
  }

  /** 转换应用层结果为共用响应。 */
  static ApplicationPermissionsVO applicationPermissions(PermissionTreeResult result) {
    return new ApplicationPermissionsVO(
        result.applicationId(),
        result.applicationName(),
        result.menus().stream()
            .map(
                menu ->
                    new MenuNodeVO(
                        menu.id(),
                        menu.name(),
                        menu.code(),
                        menu.buttons().stream()
                            .map(button -> new PermissionRefVO(button.id(), button.name(), button.code()))
                            .toList()))
            .toList(), result.status(), result.loginPermission() == null ? null : permission(result.loginPermission()));
  }

  /** 转换应用层结果为共用响应。 */
  static ApplicationVO application(ApplicationResult result) {
    return new ApplicationVO(result.id(), result.name(), result.code(), result.status());
  }

  /** 转换应用层结果为共用响应。 */
  static ApprovalOptionVO approvalOption(ApprovalOptionResult result) {
    return new ApprovalOptionVO(
        roleDetails(result.role()), result.selectable(), result.extraPermissionIds());
  }

  /** 转换应用层结果为共用响应。 */
  static BatchRoleVO batchRole(BatchRoleResult result) {
    return new BatchRoleVO(result.action(), result.affectedUsers());
  }

  /** 转换应用层结果为共用响应。 */
  static CurrentUserVO currentUser(CurrentUserResult result) {
    return new CurrentUserVO(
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
  static DepartmentNodeVO departmentNode(DepartmentNodeResult result) {
    return new DepartmentNodeVO(
        result.id(),
        result.name(),
        result.parentId(),
        result.children().stream().map(DddResponses::departmentNode).toList());
  }

  /** 转换应用层结果为共用响应。 */
  static DepartmentRefVO departmentRef(DepartmentRefResult result) {
    return new DepartmentRefVO(result.id(), result.name());
  }

  /** 转换应用层结果为共用响应。 */
  static DepartmentTreeVO departmentTree(List<DepartmentNodeResult> roots) {
    return new DepartmentTreeVO(roots.stream().map(DddResponses::departmentNode).toList());
  }

  /** 转换应用层结果为共用响应。 */
  static DepartmentVO department(DepartmentResult result) {
    return new DepartmentVO(result.id(), result.name(), result.parentId());
  }

  /** 转换应用层结果为共用响应。 */
  static EffectivePermissionVO effectivePermission(EffectivePermissionResult result) {
    return new EffectivePermissionVO(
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
  static IdentityDepartmentUserVO identityDepartmentUser(DepartmentUserResult row) {
    return new IdentityDepartmentUserVO(
        Long.toString(row.userId()), row.no(), row.name(), row.departmentId(), row.departmentName());
  }

  /** 转换应用层结果为共用响应。 */
  static IdentityDepartmentVO identityDepartment(IdentityDirectoryReader.DepartmentResult row) {
    return new IdentityDepartmentVO(row.id(), Long.toString(row.id()), row.name(), row.parentId(), row.hasChildren());
  }

  /** 转换应用层结果为共用响应。 */
  static IdentityUserVO identityUser(IdentityDirectoryReader.UserResult row) {
    return new IdentityUserVO(Long.toString(row.userId()), row.no(), row.name());
  }

  /** 转换应用层结果为共用响应。 */
  static LoginVO login(LoginResult result) {
    return new LoginVO(result.accessToken(), result.tokenType(), result.expiresIn());
  }

  /** 转换应用层结果为共用响应。 */
  static MyPermissionsVO myPermissions(MyPermissionsResult result) {
    return new MyPermissionsVO(
        roleRefList(result.businessRoles()),
        result.applications().stream().map(DddResponses::myApplicationPermissions).toList());
  }

  /** 转换应用层结果为共用响应。 */
  private static MyApplicationPermissionsVO myApplicationPermissions(MyPermissionsResult.Application app) {
    return new MyApplicationPermissionsVO(
        app.applicationId(),
        app.applicationName(),
        app.applicationCode(),
        app.menus().stream()
            .map(
                menu ->
                    new MyMenuVO(
                        menu.id(),
                        menu.name(),
                        menu.code(),
                        roleRefList(menu.sourceRoles()),
                        menu.buttons().stream()
                            .map(
                                button ->
                                    new MyPermissionRefVO(
                                        button.id(),
                                        button.name(),
                                        button.code(),
                                        roleRefList(button.sourceRoles())))
                            .toList()))
            .toList());
  }

  /** 转换应用层结果为共用响应。 */
  static OperationLogVO operationLog(OperationLogResult result) {
    return new OperationLogVO(
        result.id(),
        result.occurredAt(),
        result.actorName(),
        result.action(),
        result.targetNames(),
        result.detail(),
        result.result());
  }

  /** 转换应用层结果为共用响应。 */
  static <R, T> PageVO<T> page(PageResult<R> result, Function<R, T> mapper) {
    return new PageVO<>(
        result.items().stream().map(mapper).toList(),
        result.page(),
        result.pageSize(),
        result.total());
  }

  /** 转换应用层结果为共用响应。 */
  static PermissionCatalogVO permissionCatalog(PermissionCatalogResult result) {
    return new PermissionCatalogVO(
        result.applications().stream()
            .map(
                app ->
                    new CatalogApplicationVO(
                        app.id(),
                        app.name(),
                        app.code(),
                        app.permissions().stream()
                            .map(
                                p ->
                                    new PermissionSummaryVO(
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
  static PermissionCheckVO permissionCheck(PermissionCheckResult result) {
    return new PermissionCheckVO(result.allowed());
  }

  /** 转换应用层结果为共用响应。 */
  static PermissionRequestVO permissionRequest(PermissionRequestResult result) {
    return new PermissionRequestVO(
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
  static PermissionSummaryVO permissionSummary(PermissionSummaryResult result) {
    return new PermissionSummaryVO(
        result.id(),
        result.applicationId(),
        result.name(),
        result.code(),
        result.type(),
        result.parentId());
  }

  /** 转换应用层结果为共用响应。 */
  static PermissionVO permission(PermissionResult result) {
    return new PermissionVO(
        result.id(),
        result.applicationId(),
        result.name(),
        result.code(),
        result.type(),
        result.parentId(),
        result.apis().stream().map(DddResponses::api).toList(), result.status(),
        result.available(), "LOGIN".equals(result.type()) ? AuthorizationVO.Endpoint.login() : null);
  }

  /** 转换应用层结果为共用响应。 */
  static RequestablePermissionsVO requestablePermissions(RequestablePermissionsResult result) {
    return new RequestablePermissionsVO(
        result.applications().stream()
            .map(
                app ->
                    new RequestApplicationVO(
                        app.id(),
                        app.name(),
                        app.code(),
                        app.groups().stream()
                            .map(
                                group ->
                                    new RequestGroupVO(
                                        permissionSummary(group.menu()),
                                        group.permissions().stream()
                                            .map(DddResponses::permissionSummary)
                                            .toList()))
                            .toList()))
            .toList());
  }

  /** 转换应用层结果为共用响应。 */
  static RoleApplicationSummaryVO roleApplicationSummary(RoleApplicationSummaryResult result) {
    return new RoleApplicationSummaryVO(
        result.applicationId(), result.applicationName(), result.permissionCount());
  }

  /** 转换应用层结果为共用响应。 */
  static List<RoleApplicationSummaryVO> roleApplicationSummaryList(List<RoleApplicationSummaryResult> results) {
    return results.stream().map(DddResponses::roleApplicationSummary).toList();
  }

  /** 转换应用层结果为共用响应。 */
  static RoleCreationDetailsVO roleCreationDetails(RoleCreationDetailsResult result) {
    return new RoleCreationDetailsVO(
        roleCreationRequest(result.request()),
        result.effectivePermissions() == null
            ? null
            : result.effectivePermissions().stream().map(DddResponses::effectivePermission).toList());
  }

  /** 转换应用层结果为共用响应。 */
  static RoleCreationRequestVO roleCreationRequest(RoleCreationRequestResult result) {
    return new RoleCreationRequestVO(
        result.id(),
        result.applicantUserId(),
        result.applicantName(),
        result.name(),
        result.description(),
        result.permissionIds(),
        result.inheritedRoles().stream()
            .map(parent -> new RequestInheritedRoleVO(parent.id(), parent.name(), parent.exists()))
            .toList(),
        result.status(),
        result.reviewerUserId(),
        result.createdRoleId(),
        result.createdAt(),
        result.reviewedAt());
  }

  /** 转换应用层结果为共用响应。 */
  static RoleDetailsVO roleDetails(RoleDetailsResult result) {
    return new RoleDetailsVO(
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
  static RoleRefVO roleRef(RoleRefResult result) {
    return new RoleRefVO(result.id(), result.name());
  }

  /** 转换应用层结果为共用响应。 */
  static List<RoleRefVO> roleRefList(List<RoleRefResult> results) {
    return results.stream().map(DddResponses::roleRef).toList();
  }

  /** 转换应用层结果为共用响应。 */
  static RoleSummaryVO roleSummary(RoleSummaryResult result) {
    return new RoleSummaryVO(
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
  static UserCreatedVO userCreated(UserResult result) {
    return new UserCreatedVO(user(result));
  }

  /** 转换应用层结果为共用响应。 */
  static UserRoleVO userRole(UserRoleResult result) {
    return new UserRoleVO(result.userId(), result.roleIds());
  }

  /** 转换应用层结果为共用响应。 */
  static UserVO user(UserResult result) {
    return new UserVO(
        result.id(),
        result.username(),
        result.name(),
        departmentRef(result.department()),
        result.status().name(),
        result.departmentAdministrator(),
        roleRefList(result.businessRoles()), result.phone());
  }
}
