package com.rbac2.unified.infrastructure.fullpower.constraint;

import static com.rbac2.unified.infrastructure.persistence.entity.UserAccount.ACTIVE;
import static com.rbac2.unified.infrastructure.persistence.entity.UserAccount.DISABLED;

import com.rbac2.unified.infrastructure.persistence.ConstraintMemberStore;
import com.rbac2.unified.infrastructure.persistence.ConstraintMemberStore.Selection;
import com.rbac2.unified.infrastructure.persistence.entity.BusinessApplication;
import com.rbac2.unified.infrastructure.persistence.entity.ConstraintRule;
import com.rbac2.unified.infrastructure.persistence.mapper.ApplicationMapper;
import com.rbac2.unified.infrastructure.persistence.mapper.ConstraintRuleMapper;
import com.rbac2.unified.service.fullpower.domain.model.AuthorizationConstraints.RulePage;
import com.rbac2.unified.service.fullpower.domain.model.AuthorizationRule;
import com.rbac2.unified.service.fullpower.domain.model.AuthorizationRule.Relation;
import com.rbac2.unified.service.fullpower.domain.model.AuthorizationRule.Type;
import com.rbac2.unified.service.fullpower.domain.model.ResourceStatus;
import com.rbac2.unified.service.fullpower.domain.repository.AuthorizationRuleRepository;
import com.rbac2.unified.service.port.constraint.type.ConstraintType;
import com.rbac2.unified.service.shared.Cooccurrence;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import lombok.RequiredArgsConstructor;
import org.springframework.context.annotation.Profile;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Repository;

/** 使用共享 JPA 规则和成员表保存 FullPower 规则。 */
@Repository
@Profile("fullpower")
@RequiredArgsConstructor
public class JpaAuthorizationRuleRepository implements AuthorizationRuleRepository {
  private final ApplicationMapper applications;
  private final ConstraintRuleMapper rules;
  private final ConstraintMemberStore members;

  /** 与其他授权写入共用权限中心行锁。 */
  @Override
  public void lockChanges() {
    applications.findByCodeForUpdate(BusinessApplication.PERMISSION_CENTER).orElseThrow();
  }

  /** 从两张规则表恢复状态。 */
  @Override
  public Optional<AuthorizationRule> findById(long id) {
    return rules.findById(id).map(rule -> toState(rule, members.get(id)));
  }

  /** 批量加载启用规则和成员，供授权事务校验。 */
  @Override
  public List<AuthorizationRule> enabled(Relation relation) {
    List<ConstraintRule> selected = rules.findByStatusOrderByIdAsc(ACTIVE).stream()
        .filter(row -> relation == null || row.getRelation() == storedRelation(relation)).toList();
    Map<Long, Selection> selections = members.getAll(selected.stream().map(ConstraintRule::getId).toList());
    return selected.stream().map(row -> toState(row, selections.get(row.getId()))).toList();
  }

  /** 分页查询并批量读取对应规则的成员。 */
  @Override
  public RulePage search(Type type, Relation relation, Boolean enabled, int page, int pageSize) {
    Page<ConstraintRule> selected = rules.search(type == null ? null : ConstraintType.Type.valueOf(type.name()),
        relation == null ? null : storedRelation(relation), enabled == null ? null : status(enabled),
        PageRequest.of(page - 1, pageSize));
    Map<Long, Selection> selections = members.getAll(selected.stream().map(ConstraintRule::getId).toList());
    return new RulePage(selected.stream().map(row -> toState(row, selections.get(row.getId()))).toList(),
        selected.getTotalElements());
  }

  /** 共现环校验使用启用和停用两类配置。 */
  @Override
  public List<Cooccurrence> dependencies(Relation relation, Long excludedId) {
    List<Long> ids = rules.findByTypeAndRelationOrderByIdAsc(ConstraintType.Type.CO_OCCURRENCE,
            storedRelation(relation)).stream().map(ConstraintRule::getId)
        .filter(id -> !id.equals(excludedId)).toList();
    return members.getAll(ids).values().stream().map(Selection::dependency).toList();
  }

  /** 用共享成员存储同步成员和依赖方向。 */
  @Override
  public AuthorizationRule save(AuthorizationRule state) {
    ConstraintRule row = state.id() == null ? new ConstraintRule() : rules.findById(state.id()).orElseThrow();
    row.setName(state.name());
    row.setType(ConstraintType.Type.valueOf(state.type().name()));
    row.setRelation(storedRelation(state.relation()));
    row.setStatus(status(state.enabled()));
    row.setLimit(state.limit());
    ConstraintRule stored = rules.save(row);
    Selection selection = new Selection(state.memberIds(), state.dependency());
    members.replace(stored.getId(), stored.getRelation(), selection);
    return toState(stored, selection);
  }

  /** 修改同一事务内加载的记录。 */
  @Override
  public void updateStatus(long id, boolean enabled) {
    rules.findById(id).orElseThrow().setStatus(status(enabled));
  }

  /** 先删除成员引用，再清理规则。 */
  @Override
  public void delete(long id) {
    members.delete(id);
    rules.deleteById(id);
  }

  private ConstraintType.Relation storedRelation(Relation relation) {
    return ConstraintType.Relation.valueOf(relation.name());
  }

  private String status(boolean enabled) {
    return enabled ? ACTIVE : DISABLED;
  }

  private AuthorizationRule toState(ConstraintRule row, Selection selection) {
    return AuthorizationRule.restore(row.getId(), row.getName(), Type.valueOf(row.getType().name()),
        Relation.valueOf(row.getRelation().name()), ResourceStatus.valueOf(row.getStatus()), selection.memberIds(),
        row.getLimit(), selection.dependency(), null);
  }
}
