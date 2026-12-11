package com.rbac2.unified.service.fullpower.domain.user;

import com.rbac2.unified.service.fullpower.domain.constraint.AuthorizationChanges;
import com.rbac2.unified.service.fullpower.domain.department.DepartmentDirectory;
import com.rbac2.unified.service.fullpower.domain.department.DepartmentRepository.Department;
import com.rbac2.unified.service.fullpower.domain.user.ManagedUserRepository.Assignment;
import com.rbac2.unified.service.fullpower.domain.user.ManagedUserRepository.UserProfile;
import com.rbac2.unified.service.port.audit.gateway.OperationLogWriter;
import com.rbac2.unified.service.port.audit.gateway.OperationLogWriter.Target;
import com.rbac2.unified.service.port.audit.gateway.OperationLogWriter.UserTarget;
import com.rbac2.unified.service.port.auth.gateway.PasswordHasher;
import com.rbac2.unified.service.shared.ManagementFailure;
import com.rbac2.unified.service.shared.SessionUser;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.function.Function;
import java.util.stream.Collectors;
import lombok.RequiredArgsConstructor;
import static com.rbac2.unified.service.shared.ManagementFailure.Reason.FORBIDDEN;
import static com.rbac2.unified.service.shared.ManagementFailure.Reason.INVALID_REQUEST;
import static com.rbac2.unified.service.shared.ManagementFailure.Reason.NOT_FOUND;

/** 管理范围内的账户资料、身份任免和账号状态变更。 */
@RequiredArgsConstructor
public final class UserManagement {
  private static final String ADMIN = "DEPARTMENT_ADMIN";
  private final ManagedUserRepository users;
  private final DepartmentDirectory departments;
  private final PasswordHasher passwords;
  private final AuthorizationChanges constraints;
  private final OperationLogWriter audit;

  public record Update(String username, String name, String phone, boolean phoneProvided,
                       Long departmentId, String status, Boolean administrator) {}

  public record Account(UserProfile profile, Department department, boolean administrator, List<Assignment> businessRoles) {}

  public record Listing(List<Account> accounts, long total) {}

  /** 按管理范围和关键字查询，分页后再加载直属角色。 */
  public Listing list(SessionUser actor, Long department, String keyword, boolean includeDepartment, int page, int size) {
    Map<Long, Department> scope = departments.scope(actor, department).stream()
        .collect(Collectors.toMap(Department::id, Function.identity()));
    List<UserProfile> matches = users.inDepartments(scope.keySet()).stream()
        .filter(user -> keyword.isEmpty() || user.username().contains(keyword) || user.name().contains(keyword)
            || includeDepartment && scope.get(user.departmentId()).name().contains(keyword))
        .toList();
    List<UserProfile> current = matches.stream().skip((long) (page - 1) * size).limit(size).toList();
    Map<Long, List<Assignment>> assignments = users.assignments(current.stream().map(UserProfile::id).toList());
    return new Listing(current.stream()
        .map(user -> account(user, scope.get(user.departmentId()), assignments.getOrDefault(user.id(), List.of())))
        .toList(), matches.size());
  }

  /** 读取可管理的组织成员及其直属角色。 */
  public Account get(SessionUser actor, long id) {
    DepartmentDirectory.requireAdministrator(actor);
    UserProfile user = users.find(id).orElseThrow(UserManagement::missingUser);
    return account(user, departments.scope(actor, user.departmentId()).getFirst());
  }

  /** 登记用户时处理密码摘要、初始身份和事务内审计。 */
  public Account create(SessionUser actor, UserProfile proposed, String password, Boolean administrator) {
    Department department = departments.scope(actor, proposed.departmentId()).getFirst();
    requireManagementAuthority(actor, administrator != null);
    UserProfile user = users.create(proposed, passwords.hash(password));
    scopedAudit(actor, "新增用户", "初始状态为" + user.status(), user, department.id());
    if (Boolean.TRUE.equals(administrator)) {
      changeAdministrator(actor, user, List.of(), true);
    }
    return account(user, department);
  }

  /** 锁定账号后修改资料，状态变更和会话撤销随同提交。 */
  public Account update(SessionUser actor, long id, Update update) {
    DepartmentDirectory.requireAdministrator(actor);
    constraints.lockChanges();
    UserProfile before = users.lock(id).orElseThrow(UserManagement::missingUser);
    Department original = departments.scope(actor, before.departmentId()).getFirst();
    requireManagementAuthority(actor, update.departmentId() != null || update.administrator() != null);
    if (update.username() == null && update.name() == null && !update.phoneProvided()
        && update.departmentId() == null && update.status() == null && update.administrator() == null) {
      throw new ManagementFailure(INVALID_REQUEST, "请填写要修改的用户信息。");
    }
    Department destination = update.departmentId() == null || update.departmentId().equals(original.id())
        ? original : departments.scope(actor, update.departmentId()).getFirst();
    UserProfile after = new UserProfile(id, value(update.username(), before.username()), value(update.name(), before.name()),
        update.phoneProvided() ? update.phone() : before.phone(), destination.id(), value(update.status(), before.status()));
    if (!before.equals(after)) {
      users.save(after);
      auditProfileChanges(actor, before, after, original, destination);
    }
    List<Assignment> assigned = assignments(id);
    if (update.administrator() != null && changeAdministrator(actor, after, assigned, update.administrator())) {
      assigned = assignments(id);
    }
    return account(after, destination, assigned);
  }

  private void auditProfileChanges(SessionUser actor, UserProfile before, UserProfile after, Department original, Department destination) {
    List<String> changes = new ArrayList<>();
    if (!before.username().equals(after.username())) {
      changes.add("用户名从「" + before.username() + "」改为「" + after.username() + "」");
    }
    if (!before.name().equals(after.name())) {
      changes.add("修改姓名");
    }
    if (!Objects.equals(before.phone(), after.phone())) {
      changes.add("修改手机号");
    }
    if (!changes.isEmpty()) {
      scopedAudit(actor, "修改用户", String.join("，", changes), after, original.id());
    }
    if (!before.status().equals(after.status())) {
      constraints.validateAssignments("TOTAL_ADMIN".equals(actor.managementRole()) ? null
          : departments.managedDepartmentIds(actor));
      boolean disabled = "DISABLED".equals(after.status());
      if (disabled) {
        users.revokeSessions(after.id());
      }
      scopedAudit(actor, disabled ? "停用账号" : "启用账号",
          "状态从 " + before.status() + " 改为 " + after.status(), after, original.id());
    }
    if (!original.id().equals(destination.id())) {
      audit.recordGlobal(actor, "跨部门调动", "从「" + original.name() + "」调至「" + destination.name() + "」",
          new Target("USER", after.id(), after.name()));
    }
  }

  private boolean changeAdministrator(SessionUser actor, UserProfile user, List<Assignment> roles, boolean enabled) {
    if (roles.stream().anyMatch(role -> ADMIN.equals(role.type())) == enabled) {
      return false;
    }
    users.setDepartmentAdministrator(user.id(), enabled);
    String action = enabled ? "任命部门管理员" : "撤销部门管理员";
    audit.recordGlobal(actor, action, action, new Target("USER", user.id(), user.name()));
    return true;
  }

  private void scopedAudit(SessionUser actor, String action, String detail, UserProfile user, long originalDepartment) {
    audit.recordUserScope(actor, action, detail, List.of(new UserTarget(user.id(), user.name(), originalDepartment)));
  }

  private Account account(UserProfile user, Department department) {
    return account(user, department, assignments(user.id()));
  }

  private List<Assignment> assignments(long id) {
    return users.assignments(List.of(id)).getOrDefault(id, List.of());
  }

  private Account account(UserProfile user, Department department, List<Assignment> roles) {
    return new Account(user, department, roles.stream().anyMatch(role -> ADMIN.equals(role.type())),
        roles.stream().filter(role -> "BUSINESS".equals(role.type())).toList());
  }

  private static void requireManagementAuthority(SessionUser actor, boolean changingManagement) {
    if (changingManagement && !"TOTAL_ADMIN".equals(actor.managementRole())) {
      throw new ManagementFailure(FORBIDDEN, "只有总管理员可以调动用户或任免部门管理员。");
    }
  }

  private static ManagementFailure missingUser() {
    return new ManagementFailure(NOT_FOUND, "用户不存在。");
  }

  private static String value(String next, String current) {
    return next == null ? current : next;
  }
}
