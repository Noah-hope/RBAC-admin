package com.rbac2.unified.service.fullpower.application.user;

import static com.rbac2.unified.service.shared.ManagementFailure.Reason.NOT_FOUND;

import com.rbac2.unified.service.fullpower.domain.collaboration.AccountAccessDependencies;
import com.rbac2.unified.service.fullpower.domain.collaboration.UserDependencies;
import com.rbac2.unified.service.fullpower.domain.gateway.AccessDirectory;
import com.rbac2.unified.service.fullpower.domain.gateway.AuthorizationChanges;
import com.rbac2.unified.service.fullpower.domain.gateway.IdentityDirectoryGateway;
import com.rbac2.unified.service.fullpower.domain.gateway.LoginApplicationGateway;
import com.rbac2.unified.service.fullpower.domain.gateway.LoginIdentityGateway;
import com.rbac2.unified.service.fullpower.domain.gateway.PendingPermissionRequests;
import com.rbac2.unified.service.fullpower.domain.model.AccountAccess;
import com.rbac2.unified.service.fullpower.domain.model.ApplicationAdmission;
import com.rbac2.unified.service.fullpower.domain.model.Department;
import com.rbac2.unified.service.fullpower.domain.model.DepartmentTree;
import com.rbac2.unified.service.fullpower.domain.model.IdentityDirectory;
import com.rbac2.unified.service.fullpower.domain.model.IdentityDirectory.DepartmentPeople;
import com.rbac2.unified.service.fullpower.domain.model.IdentityDirectory.Departments;
import com.rbac2.unified.service.fullpower.domain.model.IdentityDirectory.Person;
import com.rbac2.unified.service.fullpower.domain.model.PermissionSettlement;
import com.rbac2.unified.service.fullpower.domain.model.User;
import com.rbac2.unified.service.fullpower.domain.model.User.Assignment;
import com.rbac2.unified.service.fullpower.domain.model.User.SearchPage;
import com.rbac2.unified.service.fullpower.domain.model.UserStatus;
import com.rbac2.unified.service.fullpower.domain.repository.DepartmentRepository;
import com.rbac2.unified.service.fullpower.domain.repository.ManagedUserRepository;
import com.rbac2.unified.service.fullpower.domain.repository.RoleRepository;
import com.rbac2.unified.service.fullpower.domain.repository.UserRoleRepository;
import com.rbac2.unified.service.port.audit.gateway.OperationLogWriter;
import com.rbac2.unified.service.port.auth.gateway.AuthorizationCache;
import com.rbac2.unified.service.port.auth.gateway.LoginAttemptGuard;
import com.rbac2.unified.service.port.auth.gateway.PasswordHasher;
import com.rbac2.unified.service.port.department.result.DepartmentRefResult;
import com.rbac2.unified.service.port.shared.result.PageResult;
import com.rbac2.unified.service.port.shared.result.RoleRefResult;
import com.rbac2.unified.service.port.user.query.ListIdentityDepartmentUsersQuery;
import com.rbac2.unified.service.port.user.query.ListIdentityDepartmentsQuery;
import com.rbac2.unified.service.port.user.result.BatchRoleResult;
import com.rbac2.unified.service.port.user.result.IdentityDepartmentResult;
import com.rbac2.unified.service.port.user.result.IdentityDepartmentUserResult;
import com.rbac2.unified.service.port.user.result.IdentityUserResult;
import com.rbac2.unified.service.port.user.result.UserCreatedResult;
import com.rbac2.unified.service.port.user.result.UserResult;
import com.rbac2.unified.service.port.user.result.UserRoleResult;
import com.rbac2.unified.service.shared.ManagementFailure;
import java.util.List;
import java.util.Map;
import lombok.RequiredArgsConstructor;
import org.springframework.context.annotation.Profile;
import org.springframework.stereotype.Service;

/**
 * FullPower 用户目录服务，完全对齐老师项目的 {@code *CatalogService} 风格：
 * 只负责按标识加载、加锁、通过 {@link User#attach} / {@link User#create} 装配协作依赖及结果映射，
 * 不包含任何业务判断，也不嵌套依赖其他 CatalogService。
 */
@Service
@RequiredArgsConstructor
@Profile("fullpower")
public class UserCatalogService {

  private final LoginApplicationGateway applications;
  private final LoginIdentityGateway identity;
  private final LoginAttemptGuard attempts;

  private final IdentityDirectoryGateway identities;
  private final AccessDirectory directory;
  private final RoleRepository roles;
  private final AuthorizationCache cache;
  private final ManagedUserRepository users;
  private final DepartmentRepository departments;
  private final PasswordHasher passwords;
  private final AuthorizationChanges constraints;
  private final OperationLogWriter audit;

  private final UserRoleRepository assignments;
  private final PendingPermissionRequests pending;

  /** 按 ID 纯加载组织用户并附加协作依赖，不存在时抛出 404。 */
  public User load(long id) {
    return users.find(id)
        .orElseThrow(UserCatalogService::missingUser)
        .attach(dependencies());
  }

  /** 获取授权变更锁后按 ID 加行锁加载待修改的组织用户并附加协作依赖。 */
  public User loadForUpdate(long id) {
    constraints.lockChanges();
    return users.lock(id)
        .orElseThrow(UserCatalogService::missingUser)
        .attach(dependencies());
  }

  /** 组装尚未持久化的新用户领域对象。 */
  public User newUser(String username, String name, String phone, long departmentId, UserStatus status) {
    return User.create(username, name, phone, departmentId, status, dependencies());
  }

  /** 获取授权变更锁后按 ID 加行锁加载单个待调整角色的用户并附加协作依赖。 */
  public User lockForRoleChange(long userId) {
    constraints.lockChanges();
    return assignments.lockUsers(List.of(userId)).stream()
        .findFirst()
        .orElseThrow(() -> new ManagementFailure(NOT_FOUND, "所选用户中有用户不存在。"))
        .attach(dependencies());
  }

  /** 获取授权变更锁后批量加行锁加载目标用户列表并附加协作依赖。 */
  public List<User> lockAllForRoleChange(List<Long> userIds) {
    constraints.lockChanges();
    UserDependencies deps = dependencies();
    return assignments.lockUsers(userIds).stream()
        .map(user -> user.attach(deps))
        .toList();
  }

  /** 组装用户领域对象使用的协作依赖集合。 */
  public UserDependencies dependencies() {
    return new UserDependencies(
        users,
        assignments,
        identity,
        attempts,
        new ApplicationAdmission(applications),
        new DepartmentTree(departments),
        passwords,
        constraints,
        new PermissionSettlement(pending),
        audit);
  }

  /** 将单个用户领域对象映射为共享应用结果。 */
  public UserResult toResult(User user) {
    Department department = departments.find(user.getDepartmentId()).orElseThrow();
    List<Assignment> assigned = users.assignments(List.of(user.getId())).getOrDefault(user.getId(), List.of());
    return toResult(user, department, assigned);
  }

  /** 将领域搜索分页结果批量映射为共享分页视图。 */
  public PageResult<UserResult> toPageResult(SearchPage page, int pageNum, int pageSize) {
    Map<Long, List<Assignment>> roleMap = users.assignments(page.items().stream().map(User::getId).toList());
    List<UserResult> items = page.items().stream()
        .map(user -> toResult(
            user,
            page.departments().get(user.getDepartmentId()),
            roleMap.getOrDefault(user.getId(), List.of())))
        .toList();
    return new PageResult<>(items, pageNum, pageSize, page.total());
  }

  /** 装配对外统一身份目录领域对象。 */
  public IdentityDirectory identity(long actor) {
    AccountAccess access = AccountAccess.create(actor, new AccountAccessDependencies(directory, roles, cache));
    return new IdentityDirectory(identities, access);
  }

  private UserResult toResult(User user, Department department, List<Assignment> assigned) {
    boolean administrator = assigned.stream().anyMatch(Assignment::departmentAdministrator);
    List<RoleRefResult> businessRoles = assigned.stream()
        .filter(Assignment::business)
        .map(role -> new RoleRefResult(role.id(), role.name()))
        .toList();
    return new UserResult(
        user.getId(),
        user.getUsername(),
        user.getName(),
        new DepartmentRefResult(department.id(), department.name()),
        user.getStatus().name(),
        administrator,
        businessRoles,
        user.getPhone());
  }

  private static ManagementFailure missingUser() {
    return new ManagementFailure(NOT_FOUND, "用户不存在。");
  }

  /** 映射身份目录的部门。 */
  public PageResult<IdentityDepartmentResult> toResult(Departments result, ListIdentityDepartmentsQuery query) {
    return new PageResult<>(result.items().stream().map(row -> new IdentityDepartmentResult(row.id(),
        Long.toString(row.id()), row.name(), row.parentId(), row.hasChildren())).toList(),
        query.page(), query.pageSize(), result.total());
  }

  /** 映射身份目录的部门成员。 */
  public PageResult<IdentityDepartmentUserResult> toResult(DepartmentPeople result, ListIdentityDepartmentUsersQuery query) {
    return new PageResult<>(result.items().stream().map(row -> new IdentityDepartmentUserResult(
        Long.toString(row.id()), row.username(), row.name(), result.department().id(), result.department().name()))
        .toList(), query.page(), query.pageSize(), result.total());
  }

  /** 映射身份目录的用户。 */
  public IdentityUserResult toResult(Person person) {
    return new IdentityUserResult(Long.toString(person.id()), person.username(), person.name());
  }

  /** 返回新建用户详情。 */
  public UserCreatedResult toCreatedResult(User user) {
    return new UserCreatedResult(toResult(user));
  }

  /** 将角色标识按升序输出。 */
  public UserRoleResult toResult(long userId, List<Long> roleIds) {
    return new UserRoleResult(userId, roleIds.stream().sorted().toList());
  }

  /** 返回实际变更人数。 */
  public BatchRoleResult toResult(String action, int changed) {
    return new BatchRoleResult(action, changed);
  }
}
