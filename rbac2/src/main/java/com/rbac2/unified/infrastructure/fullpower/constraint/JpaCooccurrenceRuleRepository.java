package com.rbac2.unified.infrastructure.fullpower.constraint;

import com.rbac2.unified.infrastructure.persistence.ConstraintMemberStore;
import com.rbac2.unified.infrastructure.persistence.ConstraintMemberStore.Selection;
import com.rbac2.unified.infrastructure.persistence.entity.BusinessApplication;
import com.rbac2.unified.infrastructure.persistence.entity.ConstraintRule;
import com.rbac2.unified.infrastructure.persistence.mapper.ApplicationMapper;
import com.rbac2.unified.infrastructure.persistence.mapper.ConstraintRuleMapper;
import com.rbac2.unified.service.fullpower.domain.constraint.CooccurrenceRule.Relation;
import com.rbac2.unified.service.fullpower.domain.constraint.CooccurrenceRule.State;
import com.rbac2.unified.service.fullpower.domain.constraint.CooccurrenceRuleRepository;
import com.rbac2.unified.service.port.constraint.ConstraintType;
import com.rbac2.unified.service.shared.Cooccurrence;
import java.util.List;
import java.util.Optional;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Repository;
import static com.rbac2.unified.infrastructure.persistence.entity.UserAccount.ACTIVE;
import static com.rbac2.unified.infrastructure.persistence.entity.UserAccount.DISABLED;
import static com.rbac2.unified.service.port.constraint.ConstraintType.Type.CO_OCCURRENCE;

/** 使用共享规则表和成员表存取 FullPower 共现聚合。 */
@Repository
@RequiredArgsConstructor
public class JpaCooccurrenceRuleRepository implements CooccurrenceRuleRepository {
  private final ApplicationMapper applications;
  private final ConstraintRuleMapper rules;
  private final ConstraintMemberStore members;

  /** 复用权限中心行锁，使存量校验与授权变更使用同一事务协议。 */
  @Override
  public void lockChanges() {
    applications.findByCodeForUpdate(BusinessApplication.PERMISSION_CENTER).orElseThrow();
  }

  /** 从现有成员类型恢复共现规则的方向。 */
  @Override
  public Optional<State> findById(long id) {
    return rules.findById(id)
        .filter(rule -> rule.getType() == CO_OCCURRENCE)
        .map(rule -> toState(rule, members.get(rule.getId()).dependency()));
  }

  /** 批量读取启用和停用规则的依赖边。 */
  @Override
  public List<Cooccurrence> configuredDependencies(Relation relation) {
    List<Long> ids = rules.findByTypeAndRelationOrderByIdAsc(CO_OCCURRENCE, storedRelation(relation))
        .stream().map(ConstraintRule::getId).toList();
    return members.getAll(ids).values().stream().map(Selection::dependency).toList();
  }

  /** 在同一个应用事务中写入规则和带方向的成员。 */
  @Override
  public State add(State state) {
    ConstraintRule row = new ConstraintRule();
    row.setName(state.name());
    row.setType(CO_OCCURRENCE);
    row.setRelation(storedRelation(state.relation()));
    row.setStatus(state.enabled() ? ACTIVE : DISABLED);
    rules.save(row);
    members.replace(row.getId(), row.getRelation(), new Selection(List.of(), state.dependency()));
    return toState(row, state.dependency());
  }

  /** 更新同一事务内已加载的规则状态。 */
  @Override
  public void enable(long id) {
    rules.findById(id).orElseThrow().setStatus(ACTIVE);
  }

  private ConstraintType.Relation storedRelation(Relation relation) {
    return ConstraintType.Relation.valueOf(relation.name());
  }

  private State toState(ConstraintRule rule, Cooccurrence dependency) {
    return new State(rule.getId(), rule.getName(), Relation.valueOf(rule.getRelation().name()),
        ACTIVE.equals(rule.getStatus()), dependency);
  }
}
