package com.rbac2.unified.service.fullpower.application.user;

import com.rbac2.unified.service.fullpower.application.role.PermissionGrantResultMapper;
import com.rbac2.unified.service.fullpower.domain.collaboration.UserDependencies;
import com.rbac2.unified.service.fullpower.domain.model.Api;
import com.rbac2.unified.service.fullpower.domain.model.BusinessApplication;
import com.rbac2.unified.service.fullpower.domain.model.Permission;
import com.rbac2.unified.service.fullpower.domain.model.PermissionCatalog;
import com.rbac2.unified.service.fullpower.domain.model.RoleHierarchy;
import com.rbac2.unified.service.fullpower.domain.model.RoleHierarchy.EffectivePermission;
import com.rbac2.unified.service.fullpower.domain.model.User;
import com.rbac2.unified.service.fullpower.domain.repository.ApiRepository;
import com.rbac2.unified.service.fullpower.domain.repository.BusinessApplicationRepository;
import com.rbac2.unified.service.fullpower.domain.repository.PermissionRepository;
import com.rbac2.unified.service.port.common.CurrentIdentityGateway;
import com.rbac2.unified.service.port.common.PageResult;
import com.rbac2.unified.service.port.error.BusinessException;
import com.rbac2.unified.service.port.user.command.CreateUserCommand;
import com.rbac2.unified.service.port.user.query.ListUsersQuery;
import com.rbac2.unified.service.port.user.query.PreviewMyAccessQuery;
import com.rbac2.unified.service.port.user.result.AccessPreviewResult;
import com.rbac2.unified.service.port.user.result.UserAuthorizationResult;
import com.rbac2.unified.service.port.user.result.UserAuthorizationResult.AssignedRole;
import com.rbac2.unified.service.port.user.result.UserResult;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.function.Function;
import java.util.stream.Collectors;
import lombok.RequiredArgsConstructor;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Service;

/** 加载当前用户，在管理范围内创建和查询账号，查询授权来源。 */
@Service
@RequiredArgsConstructor
@ConditionalOnProperty(name = "app.backend-strategy", havingValue = "fullpower")
public class UserCatalogService {

  private final CurrentIdentityGateway identity;
  private final UserDependencies dependencies;
  private final BusinessApplicationRepository applications;
  private final PermissionRepository permissions;
  private final ApiRepository apis;

  /** 当前用户既可以管理辖区内的用户，也可以查询自己的有效权限。 */
  public User currentUser() {
    return dependencies.users().findById(identity.currentIdentity().userId())
        .orElseThrow(() -> BusinessException.notFound("用户不存在")).attach(dependencies);
  }

  /** 管理者通过创建校验后，生成密码摘要并装配、保存新用户。 */
  public User createUser(CreateUserCommand command) {
    currentUser().requireCanCreateUser(command.username(), command.departmentId());
    String passwordHash = dependencies.hasher().hash(command.initialPassword());
    return User.create(command.username(), command.name(), command.phone(), passwordHash, command.departmentId())
        .attach(dependencies).save();
  }

  /** 仅筛选管理者可见的部门。 */
  public PageResult<UserResult> listUsers(ListUsersQuery query) {
    Set<Long> scope = currentUser().managedDepartments(query.departmentId(), query.includeChildren());
    String keyword = Objects.toString(query.keyword(), "").toLowerCase(Locale.ROOT);
    List<User> matches = dependencies.users().findByDepartmentIds(scope).stream()
        .filter(user -> query.status() == null || user.getStatus() == query.status())
        .filter(user -> query.roleId() == null || user.getRoleIds().contains(query.roleId()))
        .filter(user -> user.getUsername().toLowerCase(Locale.ROOT).contains(keyword)
            || user.getName().toLowerCase(Locale.ROOT).contains(keyword)).toList();
    long offset = Math.min(query.page() - 1, matches.size()) * query.pageSize();
    List<UserResult> items = matches.stream().skip(offset).limit(query.pageSize())
        .map(this::toResult).toList();
    return new PageResult<>(query.page(), query.pageSize(), matches.size(), items);
  }

  /** 仅预览本人在目标应用的访问资格。 */
  public AccessPreviewResult previewMyAccess(PreviewMyAccessQuery query) {
    User user = currentUser();
    BusinessApplication app = applications.findByCode(query.applicationCode())
        .orElseThrow(() -> BusinessException.notFound("应用不存在"));
    RoleHierarchy hierarchy = new RoleHierarchy(dependencies.roles().findAll());
    PermissionCatalog catalog = PermissionCatalog.forApplications(
        permissions.findByApplicationId(app.getId()), List.of(app));
    boolean login = user.hasPermission(app, Permission.LOGIN_CODE, hierarchy, catalog);
    List<String> operations = user.allowedOperations(app, hierarchy, catalog, apis.findByApplicationId(app.getId()));
    if (query.operationId() != null) {
      operations = operations.stream().filter(query.operationId()::equals).toList();
    }
    return new AccessPreviewResult(login, operations);
  }

  /** 管理端保留失效配置，本人查询只展示生效授权。 */
  public UserAuthorizationResult describeAuthorization(User user, Long applicationId, boolean management) {
    RoleHierarchy hierarchy = new RoleHierarchy(dependencies.roles().findAll());
    List<AssignedRole> assigned = hierarchy.assignments(user).stream()
        .filter(item -> management || item.effective())
        .map(item -> new AssignedRole(item.id(), hierarchy.require(item.id()).getName(), item.direct(),
            management ? item.inherited() : item.inheritedEffective(), item.effective(), item.inheritedEffective()))
        .toList();
    Map<Long, BusinessApplication> apps = applications.findAll().stream()
        .collect(Collectors.toMap(BusinessApplication::getId, Function.identity()));
    if (applicationId != null && !apps.containsKey(applicationId)) {
      throw BusinessException.notFound("应用不存在");
    }
    PermissionCatalog catalog = PermissionCatalog.forApplications(permissions.findAll(), apps.values());
    List<EffectivePermission> grants = hierarchy
        .permissionSources(user.getRoleIds(), catalog, management, user.isActive()).stream()
        .filter(item -> applicationId == null || catalog.require(item.permissionId()).belongsTo(applicationId))
        .toList();
    List<Api> endpoints = applicationId == null ? apis.findAll() : apis.findByApplicationId(applicationId);
    return new UserAuthorizationResult(assigned,
        PermissionGrantResultMapper.toResults(grants, hierarchy, catalog, apps, endpoints));
  }

  /** 返回用户资料和直接角色。 */
  public UserResult toResult(User user) {
    return new UserResult(user.getId(), user.getStatus(), user.getUsername(), user.getName(), user.getPhone(),
        user.getDepartmentId(), user.getRoleIds().stream().sorted().toList());
  }
}
