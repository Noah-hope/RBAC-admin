package com.rbac2.unified.service.fullpower.domain.user;

import static com.rbac2.unified.service.shared.ManagementFailure.Reason.INVALID_REQUEST;
import static com.rbac2.unified.service.shared.ManagementFailure.Reason.NOT_FOUND;
import static com.rbac2.unified.service.shared.ManagementFailure.Reason.OUTSIDE_MANAGEMENT_SCOPE;

import com.rbac2.unified.service.fullpower.domain.constraint.AuthorizationChanges;
import com.rbac2.unified.service.fullpower.domain.department.DepartmentDirectory;
import com.rbac2.unified.service.fullpower.domain.permission.PermissionSettlement;
import com.rbac2.unified.service.fullpower.domain.user.UserRoleRepository.Role;
import com.rbac2.unified.service.fullpower.domain.user.UserRoleRepository.User;
import com.rbac2.unified.service.shared.ManagementFailure;
import com.rbac2.unified.service.shared.SessionUser;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.TreeSet;
import lombok.RequiredArgsConstructor;

/** 计算单人或批量业务角色的拟保存配置，批量授权在校验全体目标后写入。 */
@RequiredArgsConstructor
public final class UserRoleAssignments {
  private final UserRoleRepository repository;
  private final DepartmentDirectory departments;
  private final AuthorizationChanges constraints;
  private final PermissionSettlement requests;

  /** 锁定后按本次操作人的管理范围加载目标。 */
  private Set<Long> begin(SessionUser actor) {
    constraints.lockChanges();
    return actor.totalAdmin() ? null : departments.managedDepartmentIds(actor);
  }

  /** 只记录存在变化的配置。 */
  public record Change(User user, Set<Long> selected) {
    /** 本次分配的角色。 */
    public List<Long> added() {
      return selected.stream().filter(id -> !user.roles().contains(id)).sorted().toList();
    }

    /** 本次撤销的角色。 */
    public List<Long> removed() {
      return user.roles().stream().filter(id -> !selected.contains(id)).sorted().toList();
    }
  }

  /** 一批变化及其所选角色。 */
  public record Batch(List<Change> changes, List<Role> roles) {}

  /** 整体替换单个用户的业务角色。 */
  public Change replace(SessionUser actor, long userId, Set<Long> selection) {
    Set<Long> scope = begin(actor);
    User user = targets(List.of(userId), scope).getFirst();
    roles(selection);
    Change change = new Change(user, selection);
    if (!user.roles().equals(selection)) {
      repository.replace(user, selection);
      constraints.validateAssignments(scope);
    }
    requests.settle(List.of(userId));
    return change;
  }

  /** 增量分配或撤销，其他直接角色保留。 */
  public Batch batch(SessionUser actor, List<Long> userIds, Set<Long> selection, boolean grant) {
    Set<Long> scope = begin(actor);
    List<User> users = targets(userIds, scope);
    List<Role> roles = roles(selection);
    List<Change> changes = new ArrayList<>();
    for (User user : users) {
      Set<Long> proposed = new TreeSet<>(user.roles());
      if (grant) {
        proposed.addAll(selection);
      } else {
        proposed.removeAll(selection);
      }
      if (!proposed.equals(user.roles())) {
        repository.replace(user, proposed);
        changes.add(new Change(user, proposed));
      }
    }
    if (!changes.isEmpty()) {
      constraints.validateAssignments(scope);
      requests.settle(changes.stream().map(change -> change.user().id()).toList());
    }
    return new Batch(changes, roles);
  }

  private List<User> targets(List<Long> ids, Set<Long> scope) {
    List<User> users = repository.lockUsers(ids);
    if (users.size() != ids.size()) {
      throw new ManagementFailure(NOT_FOUND, "所选用户中有用户不存在。");
    }
    if (scope != null && users.stream().anyMatch(user -> !scope.contains(user.departmentId()))) {
      throw new ManagementFailure(OUTSIDE_MANAGEMENT_SCOPE, "请选择本部门或下级部门内的用户。");
    }
    return users;
  }

  private List<Role> roles(Set<Long> ids) {
    List<Role> roles = repository.findRoles(ids);
    if (roles.size() != ids.size()) {
      throw new ManagementFailure(NOT_FOUND, "所选角色中有角色不存在。");
    }
    if (roles.stream().anyMatch(role -> !role.business())) {
      throw new ManagementFailure(INVALID_REQUEST, "这里只能分配或撤销业务角色。");
    }
    return roles;
  }
}
