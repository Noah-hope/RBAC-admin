package com.rbac2.unified;

import static com.rbac2.unified.service.port.common.ResourceStatus.ACTIVE;
import static com.rbac2.unified.service.port.constraint.TargetType.UR;
import static com.rbac2.unified.service.port.user.AssignmentAction.GRANT;
import static com.rbac2.unified.service.port.user.AssignmentAction.REVOKE;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.tuple;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import com.rbac2.unified.service.ddd.domain.model.AuthorizationConstraints;
import com.rbac2.unified.service.ddd.domain.model.AuthorizationRule;
import com.rbac2.unified.service.ddd.domain.model.CardinalityPolicy;
import com.rbac2.unified.service.ddd.domain.model.CooccurrencePolicy;
import com.rbac2.unified.service.ddd.domain.model.MutualExclusionPolicy;
import com.rbac2.unified.service.ddd.domain.model.Role;
import com.rbac2.unified.service.ddd.domain.model.RoleHierarchy;
import com.rbac2.unified.service.fullpower.domain.collaboration.UserDependencies;
import com.rbac2.unified.service.fullpower.domain.model.Department;
import com.rbac2.unified.service.fullpower.domain.model.User;
import com.rbac2.unified.service.fullpower.domain.repository.AuthorizationRuleRepository;
import com.rbac2.unified.service.fullpower.domain.repository.DepartmentRepository;
import com.rbac2.unified.service.fullpower.domain.repository.RoleRepository;
import com.rbac2.unified.service.fullpower.domain.repository.UserRepository;
import com.rbac2.unified.service.port.error.BusinessException;
import com.rbac2.unified.service.port.error.BusinessException.ConstraintMember;
import com.rbac2.unified.service.port.error.BusinessException.ConstraintViolation;
import com.rbac2.unified.service.port.error.ErrorCode;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.function.Executable;

/** DDD 校验角色继承后的授权，FullPower 通过用户聚合执行整批分配和撤销。 */
class AuthorizationBusinessTest {
  private static final long A = 11L;
  private static final long B = 12L;
  private static final long C = 13L;
  private final AuthorizationConstraints constraints = new AuthorizationConstraints(
      List.of(new CardinalityPolicy(), new MutualExclusionPolicy(), new CooccurrencePolicy()));

  @Test
  @DisplayName("BE-R5h-07 直接角色与继承角色互斥时拒绝授权")
  void inheritedMutex() {
    List<AuthorizationRule> rules = List.of(AuthorizationRule.mutex("乙丙互斥", UR, Set.of(B, C)));
    com.rbac2.unified.service.ddd.domain.model.User user = candidate(A, C);
    constraints.requireValidUserRoles(rules, List.of(user), hierarchy());
    assertThat(violations(() -> constraints.requireValidUserRoles(rules, List.of(user), hierarchy(B))))
        .extracting(v -> tuple(v.ruleName(), v.members()))
        .containsExactly(tuple("乙丙互斥", List.of(new ConstraintMember(B, "乙"), new ConstraintMember(C, "丙"))));
  }

  @Test
  @DisplayName("BE-R5h-08、BE-R5h-09 撤去直接前置角色后，继承来源仍可满足共现")
  void inheritedPrerequisite() {
    AuthorizationRule requiresBoth = AuthorizationRule.requires("丙依赖甲乙", UR, C, Set.of(A, B));
    com.rbac2.unified.service.ddd.domain.model.User user = candidate(A, B, C);
    user.replaceRoles(Set.of(A, C));
    assertThat(violations(() -> constraints.requireValidUserRoles(List.of(requiresBoth), List.of(user), hierarchy())))
        .extracting(v -> tuple(v.ruleName(), v.dependent(), v.members()))
        .containsExactly(tuple("丙依赖甲乙", new ConstraintMember(C, "丙"), List.of(new ConstraintMember(B, "乙"))));

    RoleHierarchy inherited = hierarchy(B);
    AuthorizationRule requiresB = AuthorizationRule.requires("丙依赖乙", UR, C, Set.of(B));
    constraints.requireValidUserRoles(List.of(requiresBoth, requiresB), List.of(user), inherited);
    assertThat(inherited.effectiveRoles(user.getRoleIds())).containsExactlyInAnyOrder(A, B, C);
    assertThat(user.getRoleIds()).containsExactlyInAnyOrder(A, C);
  }

  @Test
  @DisplayName("BE-R5i-09、BE-R5i-10 整批授权按有效用户去重，超过最后一个名额时不保存")
  void batchCardinality() {
    Map<Long, Set<Long>> saved = new HashMap<>(Map.of(1L, Set.of(A), 2L, Set.of(), 3L, Set.of()));
    User manager = batchManager(saved,
        com.rbac2.unified.service.fullpower.domain.model.AuthorizationRule.cardinality("乙限两人", UR, B, 2));
    assertThat(violations(() -> manager.batchAssignRoles(List.of(2L, 3L), Set.of(B), GRANT)))
        .extracting(v -> tuple(v.ruleName(), v.count(), v.maxCount())).containsExactly(tuple("乙限两人", 3, 2));
    assertThat(saved).containsEntry(1L, Set.of(A)).containsEntry(2L, Set.of()).containsEntry(3L, Set.of());

    assertThat(manager.batchAssignRoles(List.of(1L, 2L), Set.of(B), GRANT)).containsExactlyInAnyOrder(1L, 2L);
    assertThat(saved).containsEntry(1L, Set.of(A, B)).containsEntry(2L, Set.of(B)).containsEntry(3L, Set.of());
  }

  @Test
  @DisplayName("BE-R5i-11、BE-R5i-12 批量增授按最终集合校验，一人缺前置时整批撤销失败")
  void batchCooccurrence() {
    Map<Long, Set<Long>> saved = new HashMap<>(Map.of(1L, Set.of(), 2L, Set.of()));
    User manager = batchManager(saved,
        com.rbac2.unified.service.fullpower.domain.model.AuthorizationRule.requires("丙依赖乙", UR, C, Set.of(B)));
    List<Long> both = List.of(1L, 2L);
    Set<Long> dependentFirst = new LinkedHashSet<>(List.of(C, B));
    assertThat(manager.batchAssignRoles(both, dependentFirst, GRANT)).containsExactlyInAnyOrder(1L, 2L);
    assertThat(saved).containsEntry(1L, Set.of(B, C)).containsEntry(2L, Set.of(B, C));

    manager.batchAssignRoles(List.of(1L), Set.of(C), REVOKE);
    assertThat(violations(() -> manager.batchAssignRoles(both, Set.of(B), REVOKE)))
        .extracting(v -> tuple(v.ruleName(), v.dependent(), v.members()))
        .containsExactly(tuple("丙依赖乙", new ConstraintMember(C, "丙"), List.of(new ConstraintMember(B, "乙"))));
    assertThat(saved).containsEntry(1L, Set.of(B)).containsEntry(2L, Set.of(B, C));
  }

  @Test
  @DisplayName("BE-R10-16 同次授权同时违反基数和互斥时报告两条规则")
  void multipleViolations() {
    List<AuthorizationRule> rules = List.of(
        identified(21L, AuthorizationRule.cardinality("乙无名额", UR, B, 0)),
        identified(22L, AuthorizationRule.mutex("甲乙互斥", UR, Set.of(A, B))));
    com.rbac2.unified.service.ddd.domain.model.User user = candidate(A);
    user.grantRoles(Set.of(B));
    assertThat(violations(() -> constraints.requireValidUserRoles(rules, List.of(user), hierarchy())))
        .extracting(ConstraintViolation::ruleId, ConstraintViolation::ruleName)
        .containsExactlyInAnyOrder(tuple(21L, "乙无名额"), tuple(22L, "甲乙互斥"));
  }

  @Test
  @DisplayName("BE-R10-17 逐级共现要求补齐最后一级前置角色，系统不自动补授")
  void chainedPrerequisites() {
    List<AuthorizationRule> rules = List.of(AuthorizationRule.requires("甲依赖乙", UR, A, Set.of(B)),
        AuthorizationRule.requires("乙依赖丙", UR, B, Set.of(C)));
    com.rbac2.unified.service.ddd.domain.model.User user = candidate(A, B);
    Executable validate = () -> constraints.requireValidUserRoles(rules, List.of(user), hierarchy());
    assertThat(violations(validate)).extracting(ConstraintViolation::ruleName).containsExactly("乙依赖丙");
    assertThat(user.getRoleIds()).containsExactlyInAnyOrder(A, B);
    user.grantRoles(Set.of(C));
    constraints.requireValidUserRoles(rules, List.of(user), hierarchy());
    user.revokeRoles(Set.of(C));
    assertThat(violations(validate)).extracting(ConstraintViolation::ruleName).containsExactly("乙依赖丙");
  }

  @Test
  @DisplayName("BE-R10-22 共现判环包含停用规则，角色与权限的同编号成员彼此独立")
  void cooccurrenceGraphScope() {
    AuthorizationRule ab = identified(1, AuthorizationRule.requires("甲依赖乙", UR, A, Set.of(B)));
    AuthorizationRule bc = identified(2, AuthorizationRule.requires("乙依赖丙", UR, B, Set.of(C)));
    bc.changeStatus(com.rbac2.unified.service.port.common.ResourceStatus.DISABLED);
    AuthorizationRule other = AuthorizationRule.requires("权限丙依赖甲",
        com.rbac2.unified.service.port.constraint.TargetType.RP, C, Set.of(A));
    constraints.validateConfiguration(List.of(ab, bc, other));
    AuthorizationRule ca = identified(3, AuthorizationRule.requires("丙依赖甲", UR, C, Set.of(A)));
    BusinessException conflict = assertThrows(BusinessException.class,
        () -> constraints.validateConfiguration(List.of(ab, bc, ca)));
    assertThat(conflict.errorCode()).isEqualTo(ErrorCode.CONFLICT);
    // 替换第一条边后不再成环，旧边不能继续参与判定。
    AuthorizationRule replacement = AuthorizationRule.requires("乙依赖甲", UR, B, Set.of(A));
    ab.update(replacement.getName(), replacement.getKind(), UR, null, replacement.getMembers());
    constraints.validateConfiguration(List.of(ab, bc, ca));
  }

  private static List<ConstraintViolation> violations(Executable operation) {
    BusinessException error = assertThrows(BusinessException.class, operation);
    assertThat(error.errorCode()).isEqualTo(ErrorCode.CONSTRAINT_VIOLATION);
    assertThat(error.violations()).isNotEmpty().allSatisfy(item -> {
      assertThat(item.targetType()).isEqualTo(UR);
      assertThat(item.count()).isPositive();
      assertThat(item.members()).isNotEmpty().allSatisfy(member -> assertThat(member.name()).isNotBlank());
      assertThat(item.visibleHolders()).isNull();
    });
    return error.violations();
  }

  private static AuthorizationRule identified(long id, AuthorizationRule rule) {
    return AuthorizationRule.restore(id, rule.getName(), rule.getKind(), UR, ACTIVE, rule.getMaxCount(), rule.getMembers());
  }

  private static com.rbac2.unified.service.ddd.domain.model.User candidate(Long... roles) {
    return com.rbac2.unified.service.ddd.domain.model.User.restore(
        1L, "reader", "读者", "1", "test", 1L, ACTIVE, Set.of(roles));
  }

  private static RoleHierarchy hierarchy(Long... parentsOfA) {
    return new RoleHierarchy(List.of(Role.restore(A, "甲", "", ACTIVE, Set.of(parentsOfA), Set.of()),
        Role.restore(B, "乙", "", ACTIVE, Set.of(), Set.of()),
        Role.restore(C, "丙", "", ACTIVE, Set.of(), Set.of())));
  }

  /** 甲继承乙。每次读取返回独立聚合，只有仓储收到保存请求时才改变记录。 */
  private static User batchManager(Map<Long, Set<Long>> saved,
      com.rbac2.unified.service.fullpower.domain.model.AuthorizationRule rule) {
    UserRepository users = mock(UserRepository.class);
    saved.keySet().forEach(id -> when(users.findById(id)).thenAnswer(call -> Optional.of(member(id, saved.get(id)))));
    when(users.findAll()).thenAnswer(call -> saved.entrySet().stream()
        .map(entry -> member(entry.getKey(), entry.getValue())).toList());
    when(users.save(any(User.class))).thenAnswer(call -> {
      User changed = call.getArgument(0);
      saved.put(changed.getId(), changed.getRoleIds());
      return changed;
    });
    DepartmentRepository departments = mock(DepartmentRepository.class);
    when(departments.findAll()).thenReturn(List.of(Department.restore(1L, "根部门", null)));
    RoleRepository roles = mock(RoleRepository.class);
    when(roles.findAll()).thenReturn(List.of(
        com.rbac2.unified.service.fullpower.domain.model.Role.restore(A, "甲", "", ACTIVE, Set.of(B), Set.of()),
        com.rbac2.unified.service.fullpower.domain.model.Role.restore(B, "乙", "", ACTIVE, Set.of(), Set.of()),
        com.rbac2.unified.service.fullpower.domain.model.Role.restore(C, "丙", "", ACTIVE, Set.of(), Set.of())));
    AuthorizationRuleRepository rules = mock(AuthorizationRuleRepository.class);
    when(rules.findAll()).thenReturn(List.of(rule));
    return member(99L, Set.of()).attach(new UserDependencies(users, null, null, null, departments, roles, rules,
        new com.rbac2.unified.service.fullpower.domain.model.AuthorizationConstraints(List.of(
            new com.rbac2.unified.service.fullpower.domain.model.CardinalityPolicy(),
            new com.rbac2.unified.service.fullpower.domain.model.CooccurrencePolicy()))));
  }

  private static User member(long id, Set<Long> roles) {
    return User.restore(id, "reader" + id, "读者" + id, "1", "test", 1L, ACTIVE, roles);
  }
}
