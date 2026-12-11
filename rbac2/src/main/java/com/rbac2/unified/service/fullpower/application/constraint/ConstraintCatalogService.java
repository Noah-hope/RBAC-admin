package com.rbac2.unified.service.fullpower.application.constraint;

import com.rbac2.unified.service.fullpower.domain.constraint.AuthorizationRule;
import com.rbac2.unified.service.fullpower.domain.constraint.AuthorizationRule.Relation;
import com.rbac2.unified.service.fullpower.domain.constraint.AuthorizationRule.State;
import com.rbac2.unified.service.fullpower.domain.constraint.AuthorizationRule.Type;
import com.rbac2.unified.service.fullpower.domain.constraint.AuthorizationRuleRepository;
import com.rbac2.unified.service.fullpower.domain.constraint.AuthorizationRuleRepository.RulePage;
import com.rbac2.unified.service.fullpower.domain.constraint.ConstraintAuthorizationGateway;
import com.rbac2.unified.service.shared.ManagementFailure;
import java.util.Objects;
import lombok.RequiredArgsConstructor;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Service;
import static com.rbac2.unified.service.shared.ManagementFailure.Reason.NOT_FOUND;

/** 装配规则状态、仓储和授权读取端口。 */
@Service
@RequiredArgsConstructor
@ConditionalOnProperty(name = "rbac.constraint.fullpower.enabled", havingValue = "true")
public class ConstraintCatalogService {
  private final AuthorizationRuleRepository rules;
  private final ConstraintAuthorizationGateway authorization;

  /** 获取已有配置以供查询。 */
  public AuthorizationRule find(long id) {
    return assemble(requireState(id));
  }

  /** 先持有共享锁，再装配受影响的规则。 */
  public AuthorizationRule forChange(Long id, State draft) {
    rules.lockChanges();
    return assemble(id == null ? Objects.requireNonNull(draft) : requireState(id));
  }

  /** 直接分页查询，列表不加载规则的占用人数。 */
  public RulePage search(Type type, Relation relation, Boolean enabled, int page, int pageSize) {
    return rules.search(type, relation, enabled, page, pageSize);
  }

  /** 查询共现概要时需要区分依赖角色和前置角色。 */
  public java.util.Map<Long, ConstraintAuthorizationGateway.Member> members(State rule) {
    return authorization.members(rule.relation(), rule.references());
  }

  private State requireState(long id) {
    return rules.findById(id).orElseThrow(() -> new ManagementFailure(NOT_FOUND, "约束规则不存在。"));
  }

  private AuthorizationRule assemble(State state) {
    return new AuthorizationRule(state, rules, authorization);
  }
}
