package com.rbac2.unified;

import static com.rbac2.unified.service.ddd.domain.model.AuthorizationRule.CARDINALITY;
import static com.rbac2.unified.service.ddd.domain.model.AuthorizationRule.MUTEX;
import static com.rbac2.unified.service.ddd.domain.model.AuthorizationRule.MemberKind.MEMBER;
import static com.rbac2.unified.service.port.common.ResourceStatus.ACTIVE;
import static com.rbac2.unified.service.port.common.ResourceStatus.DISABLED;
import static com.rbac2.unified.service.port.constraint.TargetType.RP;
import static com.rbac2.unified.service.port.constraint.TargetType.UR;
import static com.rbac2.unified.service.port.permission.PermissionType.BUTTON;
import static org.assertj.core.api.Assertions.assertThat;
import static org.junit.jupiter.api.Assertions.assertThrows;

import com.rbac2.unified.service.ddd.domain.model.AuthorizationConstraints;
import com.rbac2.unified.service.ddd.domain.model.AuthorizationRule;
import com.rbac2.unified.service.ddd.domain.model.AuthorizationRule.Member;
import com.rbac2.unified.service.ddd.domain.model.BusinessApplication;
import com.rbac2.unified.service.ddd.domain.model.CardinalityPolicy;
import com.rbac2.unified.service.ddd.domain.model.MutualExclusionPolicy;
import com.rbac2.unified.service.ddd.domain.model.Permission;
import com.rbac2.unified.service.ddd.domain.model.PermissionCatalog;
import com.rbac2.unified.service.ddd.domain.model.Role;
import com.rbac2.unified.service.ddd.domain.model.RoleHierarchy;
import com.rbac2.unified.service.ddd.domain.model.User;
import com.rbac2.unified.service.port.error.BusinessException;
import com.rbac2.unified.service.port.error.BusinessException.ConstraintMember;
import com.rbac2.unified.service.port.error.BusinessException.ConstraintViolation;
import com.rbac2.unified.service.port.error.ErrorCode;
import java.util.List;
import java.util.Set;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.function.Executable;

/** 在 DDD 领域层检查启停后的候选授权及违规明细。 */
@DisplayName("启停对角色人数、权限名额和互斥规则的影响")
class StatusBusinessTest {
  private final AuthorizationConstraints constraints = new AuthorizationConstraints(
      List.of(new CardinalityPolicy(), new MutualExclusionPolicy()));
  private final BusinessApplication app = BusinessApplication.restore(7L, "orders", "订单", ACTIVE);
  private final Permission submit = Permission.restore(21L, 7L, null, "提交", "order:submit", BUTTON, ACTIVE);
  private final Permission approve = Permission.restore(22L, 7L, null, "审批", "order:approve", BUTTON, ACTIVE);

  @Test
  @DisplayName("BE-R5f-03 唯一名额已由另一名用户占用，恢复原用户会超过角色人数上限")
  void restoreUserOverCapacity() {
    Role reviewer = Role.restore(3L, "审核人", "", ACTIVE, Set.of(), Set.of());
    User candidate = User.restore(8L, "lin", "林晓", "1", "hash", 1L, DISABLED, Set.of(3L));
    User holder = User.restore(9L, "zhao", "赵明", "2", "hash", 1L, ACTIVE, Set.of(3L));
    AuthorizationRule limit = AuthorizationRule.restore(31L, "审核人数", CARDINALITY, UR, ACTIVE, 1,
        Set.of(new Member(3L, MEMBER)));
    List<User> users = List.of(candidate, holder);
    List<Role> roles = List.of(reviewer);
    RoleHierarchy hierarchy = new RoleHierarchy(roles);
    constraints.requireValidUserRoles(List.of(limit), users, hierarchy);
    assertThat(constraints.cardinalityHolders(limit, users, roles)).containsExactly(9L);

    candidate.changeStatus(ACTIVE);
    assertThat(constraints.cardinalityHolders(limit, users, roles)).containsExactlyInAnyOrder(8L, 9L);
    assertViolation(limit, 2, List.of(new ConstraintMember(3L, "审核人")),
        () -> constraints.requireValidUserRoles(List.of(limit), users, hierarchy));
  }

  @Test
  @DisplayName("BE-R7e-06 恢复应用会使同一角色同时取得提交和审批两项互斥权限")
  void restoreApplicationWithMutex() {
    Role role = Role.restore(3L, "订单经办人", "", ACTIVE, Set.of(), Set.of(21L, 22L));
    AuthorizationRule mutex = AuthorizationRule.restore(32L, "提交与审批互斥", MUTEX, RP, ACTIVE, null,
        Set.of(new Member(21L, MEMBER), new Member(22L, MEMBER)));
    RoleHierarchy hierarchy = new RoleHierarchy(List.of(role));
    app.changeStatus(DISABLED);
    assertThat(hierarchy.effectivePermissions(Set.of(3L), catalog())).isEmpty();
    constraints.requireValidRolePermissions(List.of(mutex), List.of(role), catalog());

    app.changeStatus(ACTIVE);
    assertThat(hierarchy.effectivePermissions(Set.of(3L), catalog())).containsExactlyInAnyOrder(21L, 22L);
    assertViolation(mutex, 1, List.of(new ConstraintMember(21L, "提交"), new ConstraintMember(22L, "审批")),
        () -> constraints.requireValidRolePermissions(List.of(mutex), List.of(role), catalog()));
  }

  @Test
  @DisplayName("BE-R10-15 停用角色、权限或应用都不释放名额，解除直接授权后才可启用零上限")
  void directPermissionKeepsSeat() {
    Role role = Role.restore(3L, "订单经办人", "", ACTIVE, Set.of(), Set.of(21L));
    AuthorizationRule limit = AuthorizationRule.restore(33L, "提交权限名额", CARDINALITY, RP, ACTIVE, 1,
        Set.of(new Member(21L, MEMBER)));
    constraints.requireValidRolePermissions(List.of(limit), List.of(role), catalog());
    limit.update(limit.getName(), CARDINALITY, RP, 0, limit.getMembers());
    assertOccupied(limit, role);

    role.changeStatus(DISABLED);
    assertOccupied(limit, role);
    role.changeStatus(ACTIVE);
    submit.changeStatus(DISABLED);
    assertOccupied(limit, role);
    submit.changeStatus(ACTIVE);
    app.changeStatus(DISABLED);
    assertOccupied(limit, role);
    app.changeStatus(ACTIVE);

    limit.changeStatus(DISABLED);
    constraints.requireValidRolePermissions(List.of(limit), List.of(role), catalog());
    limit.changeStatus(ACTIVE);
    assertOccupied(limit, role);
    role.configurePermissions(Set.of(), catalog());
    assertThat(constraints.cardinalityHolders(limit, List.of(), List.of(role))).isEmpty();
    constraints.requireValidRolePermissions(List.of(limit), List.of(role), catalog());
  }

  /** 重新读取应用状态，避免使用启停前的权限目录。 */
  private PermissionCatalog catalog() {
    return PermissionCatalog.forApplications(List.of(submit, approve), List.of(app));
  }

  /** 直接持有人名单和零上限的校验结论必须一致。 */
  private void assertOccupied(AuthorizationRule limit, Role role) {
    assertThat(constraints.cardinalityHolders(limit, List.of(), List.of(role))).containsExactly(role.getId());
    assertViolation(limit, 1, List.of(new ConstraintMember(21L, "提交")),
        () -> constraints.requireValidRolePermissions(List.of(limit), List.of(role), catalog()));
  }

  private static void assertViolation(AuthorizationRule rule, int count, List<ConstraintMember> members,
      Executable validation) {
    BusinessException failure = assertThrows(BusinessException.class, validation);
    assertThat(failure.errorCode()).isEqualTo(ErrorCode.CONSTRAINT_VIOLATION);
    assertThat(failure.violations()).containsExactly(new ConstraintViolation(
        rule.getId(), rule.getName(), rule.getTargetType(), rule.getKind(),
        count, rule.getMaxCount(), null, members, null));
  }
}
