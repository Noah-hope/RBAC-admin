package com.rbac2.unified.service.ddd.application.user;

import static com.rbac2.unified.service.shared.ManagementFailure.Reason.NOT_FOUND;

import com.rbac2.unified.service.ddd.application.constraint.ConstraintResultMapper;
import com.rbac2.unified.service.ddd.domain.model.AuthorizationConstraints;
import com.rbac2.unified.service.ddd.domain.model.AuthorizationConstraints.Snapshot;
import com.rbac2.unified.service.ddd.domain.model.AuthorizationRule;
import com.rbac2.unified.service.ddd.domain.model.Department;
import com.rbac2.unified.service.ddd.domain.model.DepartmentTree;
import com.rbac2.unified.service.ddd.domain.model.DomainPage;
import com.rbac2.unified.service.ddd.domain.model.Role;
import com.rbac2.unified.service.ddd.domain.model.RoleHierarchy;
import com.rbac2.unified.service.ddd.domain.model.RoleType;
import com.rbac2.unified.service.ddd.domain.model.User;
import com.rbac2.unified.service.ddd.domain.model.UserStatus;
import com.rbac2.unified.service.ddd.domain.repository.AuthorizationRuleRepository;
import com.rbac2.unified.service.ddd.domain.repository.DepartmentRepository;
import com.rbac2.unified.service.ddd.domain.repository.PermissionRepository;
import com.rbac2.unified.service.ddd.domain.repository.RoleRepository;
import com.rbac2.unified.service.ddd.domain.repository.SessionStore;
import com.rbac2.unified.service.ddd.domain.repository.UserRepository;
import com.rbac2.unified.service.port.audit.gateway.OperationLogWriter;
import com.rbac2.unified.service.port.audit.gateway.OperationLogWriter.Target;
import com.rbac2.unified.service.port.audit.gateway.OperationLogWriter.UserTarget;
import com.rbac2.unified.service.port.auth.gateway.PasswordHasher;
import com.rbac2.unified.service.port.department.result.DepartmentRefResult;
import com.rbac2.unified.service.port.shared.result.PageResult;
import com.rbac2.unified.service.port.shared.result.RoleRefResult;
import com.rbac2.unified.service.port.user.UserUseCase;
import com.rbac2.unified.service.port.user.command.CreateUserCommand;
import com.rbac2.unified.service.port.user.command.UpdateUserCommand;
import com.rbac2.unified.service.port.user.query.ListUsersQuery;
import com.rbac2.unified.service.port.user.result.UserCreatedResult;
import com.rbac2.unified.service.port.user.result.UserResult;
import com.rbac2.unified.service.shared.ManagementFailure;
import com.rbac2.unified.service.shared.SessionUser;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import lombok.RequiredArgsConstructor;
import org.springframework.context.annotation.Profile;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * 应用服务：用户查询、新增和修改（资料、账号状态、跨部门调动、任免部门管理员）。
 *
 * <p>只负责编排：权限守卫由 {@link SessionUser} 完成，资料变化由 {@link User} 的业务方法完成，
 * 这里负责读取和保存聚合、计算密码摘要、停用后撤销会话、写操作记录。
 * 操作记录区分用户所属部门范围和全局范围。
 */
@Service
@Profile("ddd")
@RequiredArgsConstructor
public class DddUserService implements UserUseCase {
  private final PermissionRepository permissions;
  private final UserRepository users;
  private final DepartmentRepository departments;
  private final RoleRepository roles;
  private final PasswordHasher passwords;
  private final SessionStore sessions;
  private final OperationLogWriter recorder;
  private final AuthorizationRuleRepository rules;
  private final ConstraintResultMapper constraintMapper;
  private final AuthorizationConstraints policy = new AuthorizationConstraints();

  /** 分页查询管理范围内的用户；选择部门时包括其全部下级部门。 */
  @Override
  @Transactional(readOnly = true)
  public PageResult<UserResult> list(SessionUser actor, ListUsersQuery query) {
    Long departmentId = query.departmentId();
    String keyword = query.keyword();
    boolean includeDepartmentName = query.includeDepartmentName();
    int page = query.page();
    int pageSize = query.pageSize();
    DepartmentTree tree = departments.loadTree();
    Set<Long> scope = tree.manageableDepartments(actor, departmentId);
    if (scope.isEmpty()) return new PageResult<>(List.of(), page, pageSize, 0);
    DomainPage<User> result = users.search(scope, keyword, includeDepartmentName, page, pageSize);
    RoleHierarchy hierarchy = roles.loadHierarchy();
    return new PageResult<>(
        result.items().stream().map(user -> view(user, tree, hierarchy)).toList(),
        page,
        pageSize,
        result.total());
  }

  /** 查询管理范围内的用户；没有所属部门的账号（如总管理员）视为不存在。 */
  @Override
  @Transactional(readOnly = true)
  public UserResult get(SessionUser actor, long userId) {
    actor.requireAdministrator();
    User user =
        users
            .findById(userId)
            .filter(found -> found.getDepartmentId() != null)
            .orElseThrow(DddUserService::notFound);
    DepartmentTree tree = departments.loadTree();
    tree.requireManagedDepartment(actor, user.getDepartmentId());
    return view(user, tree, roles.loadHierarchy());
  }

  /**
   * 在管理范围内的部门新增用户，只保存初始密码的摘要；总管理员可同时任命为部门管理员。
   *
   * <p>写入「新增用户」记录（按部门可见）；任命时另写「任命部门管理员」全局记录。
   */
  @Override
  @Transactional
  public UserCreatedResult create(SessionUser actor, CreateUserCommand request) {
    DepartmentTree tree = departments.loadTree();
    Department department = tree.requireManagedDepartment(actor, request.getDepartmentId());
    if (request.getDepartmentAdministrator() != null) DepartmentTree.requireOrganizationAuthority(actor);
    User user =
        User.create(
            request.getUsername(),
            request.getName(),
            department.getId(),
            passwords.hash(request.getInitialPassword()),
            UserStatus.valueOf(request.getStatus()));
    user.changePhone(request.getPhone());
    users.save(user);
    recorder.recordUserScope(
        actor, "新增用户", "初始状态为" + user.getStatus(),
        List.of(new UserTarget(user.getId(), user.getName(), user.getDepartmentId())));
    if (Boolean.TRUE.equals(request.getDepartmentAdministrator())) {
      changeDepartmentAdministrator(actor, user, true);
      users.save(user);
    }
    return new UserCreatedResult(view(user, tree, roles.loadHierarchy()));
  }

  /**
   * 修改用户。部门管理员可以修改管理范围内用户的账号、姓名和状态；调动和任免部门管理员仅限总管理员。
   *
   * <p>按资料、状态、调动、任免的顺序处理，每类有实际变化才写一条记录；资料和状态记录按调动前的部门可见。
   * 停用账号时撤销该用户的全部会话，已签发的令牌立即失效。
   */
  @Override
  @Transactional
  public UserResult update(SessionUser actor, long userId, UpdateUserCommand request) {
    rules.lockChanges();
    actor.requireAdministrator();
    User user =
        users.findOrganizationUsersForUpdate(List.of(userId)).stream()
            .findFirst()
            .orElseThrow(DddUserService::notFound);
    DepartmentTree tree = departments.loadTree();
    Department original = tree.requireManagedDepartment(actor, user.getDepartmentId());
    if (request.getDepartmentId() != null || request.getDepartmentAdministrator() != null) {
      DepartmentTree.requireOrganizationAuthority(actor);
    }
    User.requireUpdateFields(request.getUsername(), request.getName(), request.getStatus(),
        request.getDepartmentId(), request.getDepartmentAdministrator(), request.isPhoneProvided());
    Department target =
        request.getDepartmentId() == null || request.getDepartmentId().equals(original.getId())
            ? original
            : tree.requireManagedDepartment(actor, request.getDepartmentId());

    List<String> changes = new ArrayList<>();
    String oldUsername = user.getUsername();
    if (request.getUsername() != null && user.changeUsername(request.getUsername()))
      changes.add("用户名从「" + oldUsername + "」改为「" + request.getUsername() + "」");
    if (request.getName() != null && user.rename(request.getName())) {
      changes.add("修改姓名");
    }
    if (request.isPhoneProvided() && user.changePhone(request.getPhone())) {
      changes.add("修改手机号");
    }
    if (!changes.isEmpty())
      recorder.recordUserScope(
          actor, "修改用户", String.join("，", changes),
          List.of(new UserTarget(user.getId(), user.getName(), user.getDepartmentId())));

    UserStatus oldStatus = user.getStatus();
    if (request.getStatus() != null && user.changeStatus(UserStatus.valueOf(request.getStatus()))) {
      if (!user.isActive()) sessions.revokeAllOf(userId);
      recorder.recordUserScope(
          actor,
          user.isActive() ? "启用账号" : "停用账号",
          "状态从 " + oldStatus + " 改为 " + user.getStatus(),
          List.of(new UserTarget(user.getId(), user.getName(), user.getDepartmentId())));
    }
    if (user.transferTo(target.getId()))
      recorder.recordGlobal(
          actor,
          "跨部门调动",
          "从「" + original.getName() + "」调至「" + target.getName() + "」",
          new Target("USER", user.getId(), user.getName()));
    if (request.getDepartmentAdministrator() != null)
      changeDepartmentAdministrator(actor, user, request.getDepartmentAdministrator());
    users.save(user);
    validateConstraints(actor, true);
    return view(user, tree, roles.loadHierarchy());
  }

  /** 任命或撤销部门管理员，角色有实际变化才写全局记录（动作和明细相同）。 */
  private void changeDepartmentAdministrator(SessionUser actor, User user, boolean appointed) {
    long roleId = roles.findByType(RoleType.DEPARTMENT_ADMIN).orElseThrow().getId();
    if (!user.changeDepartmentAdministrator(appointed, roleId)) return;
    String action = appointed ? "任命部门管理员" : "撤销部门管理员";
    recorder.recordGlobal(actor, action, action, new Target("USER", user.getId(), user.getName()));
  }

  /** 组装用户详情：所属部门取自部门树，业务角色按 ID 升序。 */
  private static UserResult view(User user, DepartmentTree tree, RoleHierarchy hierarchy) {
    Department department = tree.find(user.getDepartmentId()).orElseThrow();
    return new UserResult(
        user.getId(),
        user.getUsername(),
        user.getName(),
        new DepartmentRefResult(department.getId(), department.getName()),
        user.getStatus().name(),
        user.isDepartmentAdministrator(hierarchy),
        user.businessRoleIds(hierarchy).stream()
            .map(roleId -> new RoleRefResult(roleId, hierarchy.nameOf(roleId)))
            .toList(), user.getPhone());
  }

  /** 用户不存在。 */
  private static ManagementFailure notFound() {
    return new ManagementFailure(NOT_FOUND, "用户不存在。");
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
