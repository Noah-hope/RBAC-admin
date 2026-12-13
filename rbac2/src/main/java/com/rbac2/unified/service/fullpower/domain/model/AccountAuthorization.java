package com.rbac2.unified.service.fullpower.domain.model;

import static com.rbac2.unified.service.shared.ManagementFailure.Reason.NOT_FOUND;
import static com.rbac2.unified.service.shared.ManagementFailure.Reason.OUTSIDE_MANAGEMENT_SCOPE;

import com.rbac2.unified.service.fullpower.domain.gateway.AuthorizationAccountGateway;
import com.rbac2.unified.service.fullpower.domain.repository.RoleRepository;
import com.rbac2.unified.service.shared.ManagementFailure;
import com.rbac2.unified.service.shared.SessionUser;
import java.util.Set;
import lombok.RequiredArgsConstructor;

/** 在管理范围内读取账号，保留停用角色和已失效的授权来源。 */
@RequiredArgsConstructor
public final class AccountAuthorization {
  private final AuthorizationAccountGateway users;
  private final RoleRepository roles;
  private final DepartmentTree departments;

  /** 管理范围内账号的资料及授权快照。 */
  public record Details(Account account, RoleHierarchy.Authorization authorization) {}

  /** 先校验部门范围再读取账号授权。 */
  public Details user(SessionUser actor, long userId) {
    Set<Long> scope = actor.totalAdmin() ? null
        : departments.managedDepartmentIds(actor);
    long department = users.department(userId)
        .orElseThrow(() -> new ManagementFailure(NOT_FOUND, "用户不存在。"));
    if (scope != null && !scope.contains(department)) {
      throw new ManagementFailure(OUTSIDE_MANAGEMENT_SCOPE, "请选择本部门或下级部门内的对象。");
    }
    Account account = users.account(userId);
    Set<Long> direct = users.directRoles(userId);
    boolean active = RoleHierarchy.ACTIVE.equals(account.status());
    return new Details(account, RoleHierarchy.from(roles.snapshot()).configured(direct, active, roles));
  }

  /** 用户的公开资料、组织位置和即时状态。 */
  public record Account(long id, String username, String name, long departmentId, String department, String status) {}
}
