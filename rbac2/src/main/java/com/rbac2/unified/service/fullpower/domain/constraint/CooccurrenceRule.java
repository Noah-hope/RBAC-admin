package com.rbac2.unified.service.fullpower.domain.constraint;

import com.rbac2.unified.service.fullpower.domain.constraint.CooccurrenceAuthorizationGateway.Member;
import com.rbac2.unified.service.fullpower.domain.constraint.CooccurrenceAuthorizationGateway.Subject;
import com.rbac2.unified.service.shared.Cooccurrence;
import com.rbac2.unified.service.shared.ManagementFailure;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import lombok.Getter;
import lombok.RequiredArgsConstructor;
import static com.rbac2.unified.service.shared.ManagementFailure.Reason.INVALID_REQUEST;

/** 有方向的授权约束，依靠协作端口完成配置校验、启用与持久化。 */
@RequiredArgsConstructor
public final class CooccurrenceRule {
  private final State state;
  private final CooccurrenceRuleRepository rules;
  private final CooccurrenceAuthorizationGateway authorization;

  /** 共现规则适用的授权关系。 */
  public enum Relation {
    USER_ROLE,
    ROLE_PERMISSION
  }

  /** 可独立持久化的规则状态。 */
  public record State(Long id, String name, Relation relation, boolean enabled, Cooccurrence dependency) {}

  /** 规则状态及用于详情的成员名称。 */
  public record Details(State state, Member dependent, List<Member> prerequisites) {}

  /** 受影响对象及其缺少的前置项。 */
  public record MissingPrerequisites(long subjectId, String subjectName, List<Long> memberIds) {}

  /** 一次规则变更无法满足的存量授权。 */
  @Getter
  @RequiredArgsConstructor
  public static final class Conflict extends RuntimeException {
    private final State state;
    private final List<MissingPrerequisites> missing;
  }

  /** 检查资源引用和同关系的依赖图，立即启用时额外检查存量授权。 */
  public Details create() {
    rules.lockChanges();
    Map<Long, Member> members = loadMembers();
    if (members.size() != state.dependency().referencedIds().size()) {
      throw new ManagementFailure(INVALID_REQUEST, "成员不存在或不适用于该约束关系。");
    }
    if (state.dependency().createsCycle(rules.configuredDependencies(state.relation()))) {
      throw new ManagementFailure(INVALID_REQUEST, "共现约束不能形成循环依赖。");
    }
    if (state.enabled()) {
      verifyExistingGrants();
    }
    return details(rules.add(state), members);
  }

  /** 在目录持有写锁时验证存量并启用。 */
  public Details enable() {
    verifyExistingGrants();
    rules.enable(state.id());
    State enabled = new State(state.id(), state.name(), state.relation(), true, state.dependency());
    return details(enabled, loadMembers());
  }

  /** 根据当前资源名称显示依赖项和前置项。 */
  public Details details() {
    return details(state, loadMembers());
  }

  private Map<Long, Member> loadMembers() {
    return authorization.members(state.relation(), state.dependency().referencedIds());
  }

  private Details details(State snapshot, Map<Long, Member> members) {
    Cooccurrence dependency = snapshot.dependency();
    return new Details(snapshot, members.get(dependency.dependentMemberId()),
        dependency.prerequisiteMemberIds().stream().map(members::get).toList());
  }

  /** 只检查拥有依赖项的主体，按主体保留各自的缺项。 */
  private void verifyExistingGrants() {
    Cooccurrence dependency = state.dependency();
    List<MissingPrerequisites> missing = new ArrayList<>();
    for (Subject holder : authorization.holders(state.relation(), dependency.dependentMemberId())) {
      List<Long> absent = dependency.missingFrom(holder.effectiveMemberIds());
      if (!absent.isEmpty()) {
        missing.add(new MissingPrerequisites(holder.id(), holder.name(), absent));
      }
    }
    if (!missing.isEmpty()) {
      throw new Conflict(state, List.copyOf(missing));
    }
  }
}
