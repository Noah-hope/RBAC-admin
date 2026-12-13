package com.rbac2.unified.infrastructure.ddd;

import com.rbac2.unified.infrastructure.persistence.ConstraintMemberStore.Selection;
import com.rbac2.unified.infrastructure.persistence.ConstraintMemberStore;
import com.rbac2.unified.infrastructure.persistence.entity.ConstraintRule;
import com.rbac2.unified.infrastructure.persistence.mapper.ApplicationMapper;
import com.rbac2.unified.infrastructure.persistence.mapper.ConstraintRuleMapper;
import com.rbac2.unified.service.ddd.domain.app.BusinessApplication;
import com.rbac2.unified.service.ddd.domain.constraint.AuthorizationRule.Relation;
import com.rbac2.unified.service.ddd.domain.constraint.AuthorizationRule.Type;
import com.rbac2.unified.service.ddd.domain.constraint.AuthorizationRule;
import com.rbac2.unified.service.ddd.domain.constraint.AuthorizationRuleRepository;
import com.rbac2.unified.service.ddd.domain.shared.DomainPage;
import com.rbac2.unified.service.ddd.domain.shared.ResourceStatus;
import com.rbac2.unified.service.port.constraint.type.ConstraintType;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import lombok.RequiredArgsConstructor;
import org.springframework.context.annotation.Profile;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Repository;

/** 使用共用规则表和成员表存取 DDD 授权约束聚合。 */
@Repository
@Profile("ddd")
@RequiredArgsConstructor
class AuthorizationRuleData implements AuthorizationRuleRepository {
  private final ApplicationMapper applications;
  private final ConstraintRuleMapper rules;
  private final ConstraintMemberStore members;

  @Override
  public void lockChanges() {
    applications.findByCodeForUpdate(BusinessApplication.PERMISSION_CENTER).orElseThrow();
  }

  @Override
  public DomainPage<AuthorizationRule> search(Type type, Relation relation, ResourceStatus status, int page, int pageSize) {
    Page<ConstraintRule> found = rules.search(type == null ? null : ConstraintType.Type.valueOf(type.name()),
        relation == null ? null : ConstraintType.Relation.valueOf(relation.name()),
        status == null ? null : status.name(), PageRequest.of(page - 1, pageSize));
    return new DomainPage<>(assemble(found.getContent()), found.getTotalElements());
  }

  @Override
  public Optional<AuthorizationRule> findById(long id) {
    return rules.findById(id).map(row -> assemble(List.of(row)).getFirst());
  }

  @Override
  public List<AuthorizationRule> findActive() {
    return assemble(rules.findByStatusOrderByIdAsc(ResourceStatus.ACTIVE.name()));
  }

  @Override
  public List<AuthorizationRule> findCooccurrences(Relation relation) {
    return assemble(rules.findByTypeAndRelationOrderByIdAsc(ConstraintType.Type.CO_OCCURRENCE,
        ConstraintType.Relation.valueOf(relation.name())));
  }

  @Override
  public AuthorizationRule save(AuthorizationRule rule) {
    ConstraintRule row = rule.id() == null ? new ConstraintRule() : rules.findById(rule.id()).orElseThrow();
    row.setType(ConstraintType.Type.valueOf(rule.type().name()));
    row.setRelation(ConstraintType.Relation.valueOf(rule.relation().name()));
    row.setName(rule.name());
    row.setStatus(rule.status().name());
    row.setLimit(rule.limit());
    rules.save(row);
    Selection selection = new Selection(rule.memberIds(), rule.dependency());
    members.replace(row.getId(), row.getRelation(), selection);
    return toDomain(row, selection);
  }

  @Override
  public void delete(AuthorizationRule rule) {
    members.delete(rule.id());
    rules.deleteById(rule.id());
  }

  private List<AuthorizationRule> assemble(List<ConstraintRule> rows) {
    Map<Long, Selection> selections = members.getAll(rows.stream().map(ConstraintRule::getId).toList());
    return rows.stream().map(row -> toDomain(row, selections.get(row.getId()))).toList();
  }

  private AuthorizationRule toDomain(ConstraintRule row, Selection selection) {
    return new AuthorizationRule(row.getId(), row.getName(), Type.valueOf(row.getType().name()),
        Relation.valueOf(row.getRelation().name()), ResourceStatus.valueOf(row.getStatus()),
        selection.memberIds(), row.getLimit(), selection.dependency());
  }
}
