package com.rbac2.unified.service.structured.user;

import cn.edu.xmu.clonefactory.util.CloneFactory;
import com.rbac2.unified.infrastructure.persistence.entity.Department;
import com.rbac2.unified.infrastructure.persistence.entity.OperationLogTarget;
import com.rbac2.unified.infrastructure.persistence.entity.Role;
import com.rbac2.unified.infrastructure.persistence.entity.UserAccount;
import com.rbac2.unified.infrastructure.persistence.entity.UserRole;
import com.rbac2.unified.infrastructure.persistence.mapper.RoleMapper;
import com.rbac2.unified.infrastructure.persistence.mapper.RoleMapper.UserRoleRow;
import com.rbac2.unified.infrastructure.persistence.mapper.SessionMapper;
import com.rbac2.unified.infrastructure.persistence.mapper.UserMapper;
import com.rbac2.unified.infrastructure.persistence.mapper.UserRoleMapper;
import com.rbac2.unified.infrastructure.security.AuthorizationIntegrity;
import com.rbac2.unified.infrastructure.security.DataProtection;
import com.rbac2.unified.service.port.department.result.DepartmentRefResult;
import com.rbac2.unified.service.port.role.result.RoleRefResult;
import com.rbac2.unified.service.port.shared.result.PageResult;
import com.rbac2.unified.service.port.user.command.CreateUserCommand;
import com.rbac2.unified.service.port.user.command.UpdateUserCommand;
import com.rbac2.unified.service.port.user.query.ListUsersQuery;
import com.rbac2.unified.service.port.user.result.UserCreatedResult;
import com.rbac2.unified.service.port.user.result.UserResult;
import com.rbac2.unified.service.shared.ManagementFailure;
import com.rbac2.unified.service.shared.SessionUser;
import com.rbac2.unified.service.structured.audit.StructuredOperationLogService;
import com.rbac2.unified.service.structured.constraint.StructuredConstraintService;
import com.rbac2.unified.service.structured.department.StructuredDepartmentService;
import com.rbac2.unified.service.structured.shared.DuplicateKeys;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.function.Function;
import java.util.stream.Collectors;
import lombok.RequiredArgsConstructor;
import org.springframework.context.annotation.Profile;
import com.rbac2.unified.service.port.auth.gateway.PasswordHasher;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import static com.rbac2.unified.service.shared.ManagementFailure.Reason.FORBIDDEN;
import static com.rbac2.unified.service.shared.ManagementFailure.Reason.INVALID_REQUEST;
import static com.rbac2.unified.service.shared.ManagementFailure.Reason.NOT_FOUND;

/**
 * 用户管理：管理员在管理范围内新增、查询和修改用户；调动部门和任免部门管理员只限总管理员。
 *
 * <p>停用账号时立即撤销该用户的全部会话。
 */
@Service
@Profile("structured")
@RequiredArgsConstructor
public class StructuredUserService implements com.rbac2.unified.service.port.user.UserUseCase {

  private static final String USERNAME_UNIQUE = "uq_user_username";

  private static final String USERNAME_TAKEN = "该用户名已存在。";

  private final UserMapper users;

  private final StructuredDepartmentService departments;

  private final RoleMapper roles;

  private final UserRoleMapper userRoles;

  private final SessionMapper sessions;

  private final PasswordHasher passwords;
  private final DataProtection protection;
  private final StructuredConstraintService constraints;
  private final AuthorizationIntegrity integrity;

  private final StructuredOperationLogService operationLogs;

  /**
   * 分页查询管理范围内的用户。
   *
   * @param actor 当前操作人，必须是管理员
   * @param departmentId 只查该部门及其下级部门，可为 {@code null}
   * @param keyword 匹配姓名或用户名，空串表示不过滤
   * @param includeDepartmentName 关键字是否也匹配部门名称
   * @param page 页码，从 1 开始
   * @param pageSize 每页条数
   * @return 按 ID 排序的一页用户
   * @throws ManagementFailure 部门不存在或超出管理范围
   */
  @Transactional(readOnly = true)
  @Override
  public PageResult<UserResult> list(SessionUser actor, ListUsersQuery query) {
    Long departmentId = query.departmentId();
    String keyword = query.keyword();
    boolean includeDepartmentName = query.includeDepartmentName();
    int page = query.page();
    int pageSize = query.pageSize();
    Map<Long, Department> scope =
        departments.managedDepartments(actor, departmentId).stream()
            .collect(Collectors.toMap(department -> department.getId(), Function.identity()));
    if (scope.isEmpty()) {
      return new PageResult<>(List.of(), page, pageSize, 0);
    }

    List<UserAccount> matches = users.search(scope.keySet(), "", false,
        org.springframework.data.domain.Pageable.unpaged()).stream()
        .filter(user -> keyword.isEmpty() || user.getUsername().contains(keyword)
            || protection.name(user).contains(keyword)
            || includeDepartmentName && scope.get(user.getDepartmentId()).getName().contains(keyword))
        .toList();
    List<UserAccount> currentPage = matches.stream().skip((long) (page - 1) * pageSize).limit(pageSize).toList();
    List<Long> ids = currentPage.stream().map(UserAccount::getId).toList();
    Map<Long, List<UserRoleRow>> assigned =
        ids.isEmpty()
            ? Map.<Long, List<UserRoleRow>>of()
            : roles.findAssignedRoles(ids).stream()
                .collect(Collectors.groupingBy(UserRoleRow::getUserId));
    List<UserResult> items =
        currentPage.stream()
            .map(
                user ->
                    view(
                        user,
                        scope.get(user.getDepartmentId()),
                        assigned.getOrDefault(user.getId(), List.of())))
            .toList();
    return new PageResult<>(items, page, pageSize, matches.size());
  }

  /**
   * 查询管理范围内的用户详情。
   *
   * @param actor 当前操作人，必须是管理员
   * @param id 用户 ID
   * @return 用户详情
   * @throws ManagementFailure 用户不存在为 NOT_FOUND，超出管理范围为 OUTSIDE_MANAGEMENT_SCOPE
   */
  @Transactional(readOnly = true)
  @Override
  public UserResult get(SessionUser actor, long id) {
    UserAccount user = requireUser(actor, id);
    Department department = departments.requireManagedDepartment(actor, user.getDepartmentId());
    integrity.verifyUser(user);
    return view(user, department, roles.findAssignedRoles(List.of(id)));
  }

  /**
   * 在管理范围内的部门中新增用户，密码保存为摘要。
   *
   * @param actor 当前操作人，必须是管理员；同时任免部门管理员时必须是总管理员
   * @param request 用户资料和初始密码
   * @return 新增的用户
   * @throws ManagementFailure 部门超出管理范围、无权任免部门管理员或用户名重复
   */
  @Transactional
  @Override
  public UserCreatedResult create(SessionUser actor, CreateUserCommand request) {
    Department department = departments.requireManagedDepartment(actor, request.getDepartmentId());
    requireManagementAuthority(actor, request.getDepartmentAdministrator() != null);

    UserAccount user = CloneFactory.copy(new UserAccount(), request);
    user.setPasswordHash(passwords.hash(request.getInitialPassword()));
    protection.protect(user, request.getName(), request.getPhone());
    DuplicateKeys.saveAndFlush(users, user, USERNAME_UNIQUE, USERNAME_TAKEN);
    integrity.signUser(user);

    operationLogs.recordUserChange(
        actor, "新增用户", "初始状态为" + user.getStatus(), user, department.getId());
    if (Boolean.TRUE.equals(request.getDepartmentAdministrator())) {
      setDepartmentAdministrator(actor, user, true);
    }
    return new UserCreatedResult(
        view(user, department, roles.findAssignedRoles(List.of(user.getId()))));
  }

  /**
   * 部分修改用户资料、状态、所属部门和部门管理员身份。
   *
   * <p>先锁定用户行再修改，避免并发修改互相覆盖。普通资料和状态变更按原部门写入用户范围的记录，
   * 让原部门管理员能看到；跨部门调动写入全局记录。
   *
   * @param actor 当前操作人，必须是管理员；调动部门或任免部门管理员时必须是总管理员
   * @param id 用户 ID
   * @param request 要修改的字段，至少一项
   * @return 修改后的用户
   * @throws ManagementFailure 用户不存在、超出管理范围、无权调动、没有任何字段或用户名重复
   */
  @Transactional
  @Override
  public UserResult update(SessionUser actor, long id, UpdateUserCommand request) {
    StructuredDepartmentService.requireAdministrator(actor);
    constraints.lockForChange();
    UserAccount user =
        users.findOrganizationUsersForUpdate(List.of(id)).stream()
            .findFirst()
            .orElseThrow(() -> new ManagementFailure(NOT_FOUND, "用户不存在。"));
    integrity.verifyUser(user);
    String oldName = protection.name(user);
    String oldPhone = protection.phone(user);
    Department originalDepartment = departments.requireManagedDepartment(actor, user.getDepartmentId());
    requireManagementAuthority(
        actor, request.getDepartmentId() != null || request.getDepartmentAdministrator() != null);
    if (request.getUsername() == null
        && request.getName() == null
        && request.getStatus() == null
        && request.getDepartmentId() == null
        && request.getDepartmentAdministrator() == null && !request.isPhoneProvided()) {
      throw new ManagementFailure(INVALID_REQUEST, "请填写要修改的用户信息。");
    }

    Department department =
        request.getDepartmentId() == null
                || request.getDepartmentId().equals(originalDepartment.getId())
            ? originalDepartment
            : departments.requireManagedDepartment(actor, request.getDepartmentId());
    List<String> changes = new ArrayList<>();
    if (request.getUsername() != null && !request.getUsername().equals(user.getUsername())) {
      changes.add("用户名从「" + user.getUsername() + "」改为「" + request.getUsername() + "」");
      user.setUsername(request.getUsername());
      DuplicateKeys.saveAndFlush(users, user, USERNAME_UNIQUE, USERNAME_TAKEN);
    }
    String name = request.getName() == null ? oldName : request.getName();
    String phone = request.isPhoneProvided() ? request.getPhone() : oldPhone;
    if (!name.equals(oldName)) {
      changes.add("修改姓名");
    }
    if (!java.util.Objects.equals(phone, oldPhone)) {
      changes.add("修改手机号");
    }
    protection.protect(user, name, phone);
    if (!changes.isEmpty()) {
      operationLogs.recordUserChange(
          actor, "修改用户", String.join("，", changes), user, originalDepartment.getId());
    }
    if (request.getStatus() != null && !request.getStatus().equals(user.getStatus())) {
      boolean disabled = UserAccount.DISABLED.equals(request.getStatus());
      String detail = "状态从 " + user.getStatus() + " 改为 " + request.getStatus();
      user.setStatus(request.getStatus());
      protection.signProfile(user);
      constraints.validateAssignments(actor);
      if (disabled) {
        sessions.revokeAllForUser(id);
      }
      operationLogs.recordUserChange(
          actor, disabled ? "停用账号" : "启用账号", detail, user, originalDepartment.getId());
    }
    if (!department.getId().equals(originalDepartment.getId())) {
      user.setDepartmentId(department.getId());
      protection.signProfile(user);
      operationLogs.recordGlobalChange(
          actor,
          "跨部门调动",
          "从「" + originalDepartment.getName() + "」调至「" + department.getName() + "」",
          OperationLogTarget.USER,
          id,
          protection.name(user));
    }
    if (request.getDepartmentAdministrator() != null) {
      setDepartmentAdministrator(actor, user, request.getDepartmentAdministrator());
    }
    return view(user, department, roles.findAssignedRoles(List.of(id)));
  }

  /** 查找属于某个部门的用户；不属于任何部门的账号（如总管理员）视为不存在。 */
  private UserAccount requireUser(SessionUser actor, long id) {
    StructuredDepartmentService.requireAdministrator(actor);
    return users
        .findById(id)
        .filter(user -> user.getDepartmentId() != null && user.getDeletedAt() == null)
        .orElseThrow(() -> new ManagementFailure(NOT_FOUND, "用户不存在。"));
  }

  /** 调动部门或任免部门管理员时要求操作人是总管理员。 */
  private static void requireManagementAuthority(SessionUser actor, boolean changingManagement) {
    if (changingManagement && !StructuredDepartmentService.isTotalAdmin(actor)) {
      throw new ManagementFailure(FORBIDDEN, "只有总管理员可以调动用户或任免部门管理员。");
    }
  }

  /** 任命或撤销部门管理员；身份未变化时不做任何事，也不写操作记录。 */
  private void setDepartmentAdministrator(SessionUser actor, UserAccount user, boolean enabled) {
    Role role = roles.findByRoleType(Role.DEPARTMENT_ADMIN);
    UserRole.Key key = new UserRole.Key(user.getId(), role.getId());
    if (userRoles.existsById(key) == enabled) {
      return;
    }
    if (enabled) {
      UserRole assignment = new UserRole();
      assignment.setUserId(user.getId());
      assignment.setRoleId(role.getId());
      userRoles.save(assignment);
    } else {
      userRoles.deleteById(key);
    }
    integrity.signUser(user);
    String action = enabled ? "任命部门管理员" : "撤销部门管理员";
    operationLogs.recordGlobalChange(
        actor, action, action, OperationLogTarget.USER, user.getId(), protection.name(user));
  }

  /** 组装用户响应：只列出业务角色，部门管理员身份单独标出。 */
  private UserResult view(
      UserAccount user, Department department, List<UserRoleRow> assigned) {
    List<RoleRefResult> businessRoles =
        assigned.stream()
            .filter(role -> Role.BUSINESS.equals(role.getRoleType()))
            .map(role -> new RoleRefResult(role.getId(), role.getName()))
            .toList();
    boolean departmentAdmin =
        assigned.stream().anyMatch(role -> Role.DEPARTMENT_ADMIN.equals(role.getRoleType()));
    return new UserResult(
        user.getId(),
        user.getUsername(),
        protection.name(user),
        new DepartmentRefResult(department.getId(), department.getName()),
        user.getStatus(),
        departmentAdmin,
        businessRoles,
        protection.phone(user));
  }
}
