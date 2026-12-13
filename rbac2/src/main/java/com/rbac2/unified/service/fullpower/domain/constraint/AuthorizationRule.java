package com.rbac2.unified.service.fullpower.domain.constraint;

import com.rbac2.unified.service.fullpower.domain.constraint.ConstraintAuthorizationGateway.Member;
import com.rbac2.unified.service.fullpower.domain.constraint.ConstraintAuthorizationGateway.Snapshot;
import com.rbac2.unified.service.fullpower.domain.constraint.ConstraintAuthorizationGateway.Subject;
import com.rbac2.unified.service.shared.Cooccurrence;
import com.rbac2.unified.service.shared.ManagementFailure;
import java.util.List;
import java.util.Map;
import java.util.Set;
import lombok.Getter;
import lombok.RequiredArgsConstructor;
import static com.rbac2.unified.service.shared.ManagementFailure.Reason.INVALID_REQUEST;

/** 授权规则负责配置校验、存量授权判定和保存。 */
@RequiredArgsConstructor
public final class AuthorizationRule {
  private final State state;
  private final AuthorizationRuleRepository rules;
  private final ConstraintAuthorizationGateway authorization;

  /** 规则约束的两类授权关系。 */
  public enum Relation {
    USER_ROLE, ROLE_PERMISSION
  }

  /** 规则支持人数上限、互斥组和有向前置关系。 */
  public enum Type {
    CARDINALITY, MUTUAL_EXCLUSION, CO_OCCURRENCE
  }

  /** 规则的持久化状态。 */
  public record State(Long id, String name, Type type, Relation relation, boolean enabled,
                      List<Long> memberIds, Integer limit, Cooccurrence dependency) {
    /** 返回配置中的全部资源引用。 */
    public List<Long> references() {
      return dependency == null ? memberIds : dependency.referencedIds();
    }
  }

  /** 详情读取所需的成员名称与基数占用人。 */
  public record Details(State state, Map<Long, Member> members, List<Subject> holders) {}

  /** 一次失败所涉及的主体、已拥有的互斥项或缺失的前置项。 */
  public record Violation(List<Subject> subjects, List<Long> present, List<Long> missing, Integer actual) {}

  /** 保存失败时提供规则和明细，交由应用入口映射为共享响应。 */
  @Getter
  @RequiredArgsConstructor
  public static final class Conflict extends RuntimeException {
    private final State state;
    private final List<Violation> violations;
  }

  /** 在事务内验证新配置并保存，编辑保留原有规则类型。 */
  public Details configure(State proposed) {
    if (state.type() != proposed.type()) {
      throw new ManagementFailure(INVALID_REQUEST, "约束类型不能修改。");
    }
    Map<Long, Member> members = authorization.members(proposed.relation(), proposed.references());
    if (members.size() != proposed.references().size()) {
      throw new ManagementFailure(INVALID_REQUEST, "成员不存在或不适用于该约束关系。");
    }
    if (proposed.dependency() != null
        && proposed.dependency().createsCycle(rules.dependencies(proposed.relation(), proposed.id()))) {
      throw new ManagementFailure(INVALID_REQUEST, "共现约束不能形成循环依赖。");
    }
    List<Subject> holders = holders(proposed);
    if (proposed.enabled()) {
      requireSatisfied(proposed, holders);
    }
    return new Details(rules.save(proposed), members, holders);
  }

  /** 启用前检验存量授权，关闭时保留配置和成员。 */
  public Details changeStatus(boolean enabled) {
    State updated = new State(state.id(), state.name(), state.type(), state.relation(), enabled,
        state.memberIds(), state.limit(), state.dependency());
    List<Subject> holders = holders(updated);
    if (enabled) {
      requireSatisfied(updated, holders);
    }
    rules.updateStatus(state.id(), enabled);
    return describe(updated, holders);
  }

  /** 删除规则本身和其成员引用。 */
  public String remove() {
    rules.delete(state.id());
    return state.name();
  }

  /** 查询详情时只对基数规则读取占用人数。 */
  public Details details() {
    return describe(state, holders(state));
  }

  private Details describe(State rule, List<Subject> holders) {
    return new Details(rule, authorization.members(rule.relation(), rule.references()), holders);
  }

  private List<Subject> holders(State rule) {
    return rule.type() == Type.CARDINALITY
        ? authorization.snapshot().holders(rule.relation(), rule.memberIds().getFirst()) : List.of();
  }

  private void requireSatisfied(State rule, List<Subject> holders) {
    List<Violation> violations = rule.type() == Type.CARDINALITY
        ? checkLimit(rule, holders) : checkGroups(rule, authorization.snapshot(), false);
    if (!violations.isEmpty()) {
      throw new Conflict(rule, violations);
    }
  }

  /** 使用拟提交的授权验证已有规则。用户角色变更不需要复查角色图配置。 */
  public List<Violation> violations(Snapshot snapshot, boolean assignmentsOnly) {
    return state.type() == Type.CARDINALITY
        ? checkLimit(state, snapshot.holders(state.relation(), state.memberIds().getFirst()))
        : checkGroups(state, snapshot, assignmentsOnly);
  }

  private List<Violation> checkLimit(State rule, List<Subject> holders) {
    return holders.size() > rule.limit()
        ? List.of(new Violation(holders, null, null, holders.size())) : List.of();
  }

  private List<Violation> checkGroups(State rule, Snapshot snapshot, boolean assignmentsOnly) {
    boolean checkInheritance = !assignmentsOnly && rule.type() == Type.MUTUAL_EXCLUSION;
    return snapshot.grants(rule.relation(), checkInheritance).stream()
        .map(grant -> violation(rule, grant.subject(), grant.members()))
        .flatMap(java.util.Optional::stream).toList();
  }

  private java.util.Optional<Violation> violation(State rule, Subject subject, Set<Long> effective) {
    List<Long> missing = rule.dependency() == null ? List.of() : rule.dependency().missingFrom(effective);
    if (!missing.isEmpty()) {
      return java.util.Optional.of(new Violation(List.of(subject), null, missing, null));
    }
    if (rule.type() == Type.MUTUAL_EXCLUSION) {
      List<Long> present = rule.memberIds().stream().filter(effective::contains).toList();
      if (present.size() > 1) {
        return java.util.Optional.of(new Violation(List.of(subject), present, null, null));
      }
    }
    return java.util.Optional.empty();
  }
}
