package com.rbac2.unified.service.fullpower.domain.model;

import com.rbac2.unified.service.fullpower.domain.collaboration.AuthorizationRuleDependencies;
import com.rbac2.unified.service.fullpower.domain.gateway.ConstraintAuthorizationGateway;
import com.rbac2.unified.service.fullpower.domain.model.AuthorizationRule.Details;
import com.rbac2.unified.service.fullpower.domain.model.AuthorizationRule.Relation;
import com.rbac2.unified.service.fullpower.domain.model.AuthorizationRule.Type;
import com.rbac2.unified.service.fullpower.domain.repository.AuthorizationRuleRepository;
import com.rbac2.unified.service.shared.SessionUser;
import java.util.List;
import java.util.Map;
import java.util.Set;
import lombok.RequiredArgsConstructor;

/** 在同一授权快照上校验所有启用规则，汇总违规信息和规则摘要。 */
@RequiredArgsConstructor
public final class AuthorizationConstraints {
  private final AuthorizationRuleDependencies dependencies;

  /** 规则及其违反明细。 */
  public record Failure(AuthorizationRule rule, AuthorizationRule.Violation violation) {}

  /** 包含成员信息的规则查询页。 */
  public record Page(List<Details> rules, long total) {}

  /** 本轮启用规则共用同一份授权快照。 */
  public static List<Failure> violations(Relation affected, AuthorizationRuleRepository rules,
      ConstraintAuthorizationGateway authorization) {
    List<AuthorizationRule> enabled = rules.enabled(affected);
    if (enabled.isEmpty()) {
      return List.of();
    }
    ConstraintAuthorizationGateway.Snapshot snapshot = authorization.snapshot();
    return enabled.stream().flatMap(rule -> rule.violations(snapshot, affected != null).stream()
        .map(violation -> new Failure(rule, violation))).toList();
  }

  /** 列表只补齐共现成员，不读取基数占用明细。 */
  public Page search(SessionUser actor, Type type, Relation relation, String status, int page, int size) {
    actor.requireTotalAdmin();
    Boolean enabled = status == null ? null : ResourceStatus.ACTIVE.name().equals(status);
    RulePage found = dependencies.rules().search(type, relation, enabled, page, size);
    return new Page(found.rules().stream().map(rule -> new Details(rule, rule.dependency() == null
        ? Map.of() : dependencies.authorization().members(rule.relation(), rule.references()), List.of())).toList(), found.total());
  }

  /** 可配置的角色或应用权限。 */
  public record Member(long id, String name, Long applicationId, String applicationName) {}

  /** 持有角色的用户或配置权限的角色。 */
  public record Subject(long id, String name, Long departmentId) {}

  /** 主体的授权图中可用于规则判定的成员。 */
  public record Grant(Subject subject, Set<Long> members) {}

  /** 一页规则的状态及总条数。 */
  public record RulePage(List<AuthorizationRule> rules, long total) {}
}
