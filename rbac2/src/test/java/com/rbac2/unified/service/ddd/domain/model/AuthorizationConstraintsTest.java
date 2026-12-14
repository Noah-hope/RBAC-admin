package com.rbac2.unified.service.ddd.domain.model;

import static org.assertj.core.api.Assertions.assertThat;

import com.rbac2.unified.service.ddd.domain.model.AuthorizationConstraints.ScopedViolation;
import com.rbac2.unified.service.ddd.domain.model.AuthorizationConstraints.Snapshot;
import com.rbac2.unified.service.ddd.domain.model.AuthorizationConstraints.Subject;
import com.rbac2.unified.service.ddd.domain.model.AuthorizationRule.Relation;
import com.rbac2.unified.service.ddd.domain.model.AuthorizationRule.Type;
import java.util.List;
import java.util.Set;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/** 验证约束启用、授权变更和冲突主体的可见范围。 */
class AuthorizationConstraintsTest {
  private final AuthorizationConstraints policy = new AuthorizationConstraints();
  private final AuthorizationRule userLimit = new AuthorizationRule(1L, "角色名额", Type.CARDINALITY,
      Relation.USER_ROLE, ResourceStatus.ACTIVE, List.of(10L), 1, null);
  private final AuthorizationRule roleLimit = new AuthorizationRule(2L, "权限名额", Type.CARDINALITY,
      Relation.ROLE_PERMISSION, ResourceStatus.ACTIVE, List.of(100L), 1, null);
  private final List<Role> roles = List.of(
      new Role(10L, "教师", "", RoleType.BUSINESS, Set.of(100L), Set.of()),
      new Role(11L, "助教", "", RoleType.BUSINESS, Set.of(100L), Set.of()));
  private final Snapshot snapshot = new Snapshot(roles, RoleHierarchy.of(roles), List.of(
      new User(1L, "li", "李", 3L, "hash", UserStatus.ACTIVE, Set.of(10L)),
      new User(2L, "wu", "吴", 4L, "hash", UserStatus.ACTIVE, Set.of(10L))),
      new PermissionCatalog(List.of(new Permission(100, 1, null, "课程", "course:view", PermissionType.MENU))));

  @Test
  @DisplayName("RBAC2：仅启用的规则检查已有冲突，总管理员可见全部冲突主体")
  void 启用时检查全部主体() {
    assertThat(policy.evaluateEnabled(userLimit.withStatus(ResourceStatus.DISABLED), snapshot)).isEmpty();
    ScopedViolation failure = policy.evaluateEnabled(userLimit, snapshot).getFirst();
    assertThat(failure.visibleSubjects()).extracting(Subject::id).containsExactly(1L, 2L);
    assertThat(failure.omittedCount()).isZero();
    assertThat(policy.evaluateVisible(List.of(userLimit), snapshot, true, null)).containsExactly(failure);
  }

  @Test
  @DisplayName("RBAC2：仅有权限规则时分配用户角色无需加载快照")
  void 加载快照前判断适用规则() {
    assertThat(policy.hasApplicableRules(List.of(), false)).isFalse();
    assertThat(policy.hasApplicableRules(List.of(roleLimit), true)).isFalse();
    assertThat(policy.hasApplicableRules(List.of(roleLimit, userLimit), true)).isTrue();
    assertThat(policy.hasApplicableRules(List.of(roleLimit), false)).isTrue();
  }

  @Test
  @DisplayName("RBAC2：仅分配用户角色时跳过权限规则，隐藏范围外用户并保留实际占用")
  void 部门范围仅影响可见用户() {
    List<ScopedViolation> failures = policy.evaluateVisible(
        List.of(roleLimit, userLimit), snapshot, true, Set.of(3L));
    assertThat(failures).hasSize(1);
    ScopedViolation failure = failures.getFirst();
    assertThat(failure.visibleSubjects()).containsExactly(new Subject(1L, "李", 3L));
    assertThat(failure.omittedCount()).isOne();
    assertThat(failure.violation().actual()).isEqualTo(2);
  }

  @Test
  @DisplayName("RBAC2：空部门范围仍保留用户冲突和全部角色主体")
  void 角色不受部门范围限制() {
    List<ScopedViolation> failures = policy.evaluateVisible(
        List.of(userLimit, roleLimit), snapshot, false, Set.of());
    assertThat(failures.getFirst().visibleSubjects()).isEmpty();
    assertThat(failures.getFirst().omittedCount()).isEqualTo(2);
    assertThat(failures.getLast().visibleSubjects()).extracting(Subject::id).containsExactly(10L, 11L);
    assertThat(failures.getLast().omittedCount()).isZero();
  }
}
