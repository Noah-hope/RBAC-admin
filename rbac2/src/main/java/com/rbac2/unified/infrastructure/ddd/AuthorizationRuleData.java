package com.rbac2.unified.infrastructure.ddd;

import com.rbac2.unified.infrastructure.persistence.ConstraintMemberStore.Selection;
import com.rbac2.unified.infrastructure.persistence.ConstraintMemberStore;
import com.rbac2.unified.infrastructure.persistence.entity.ConstraintRule;
import com.rbac2.unified.infrastructure.persistence.mapper.ApplicationMapper;
import com.rbac2.unified.infrastructure.persistence.mapper.ConstraintRuleMapper;
import com.rbac2.unified.service.ddd.domain.model.AuthorizationRule.Relation;
import com.rbac2.unified.service.ddd.domain.model.AuthorizationRule.Type;
import com.rbac2.unified.service.ddd.domain.model.AuthorizationRule;
import com.rbac2.unified.service.ddd.domain.model.BusinessApplication;
import com.rbac2.unified.service.ddd.domain.model.DomainPage;
import com.rbac2.unified.service.ddd.domain.model.ResourceStatus;
import com.rbac2.unified.service.ddd.domain.repository.AuthorizationRuleRepository;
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

  /** 在授权变更事务中串行校验约束。 */
  @Override
  public void lockChanges() {
    applications.findByCodeForUpdate(BusinessApplication.PERMISSION_CENTER).orElseThrow();
  }

  /** 按类型、授权关系和状态分页加载规则。 */
  @Override
  public DomainPage<AuthorizationRule> search(Type type, Relation relation, ResourceStatus status, int page, int pageSize) {
    Page<ConstraintRule> found = rules.search(type == null ? null : ConstraintType.Type.valueOf(type.name()),
        relation == null ? null : ConstraintType.Relation.valueOf(relation.name()),
        status == null ? null : status.name(), PageRequest.of(page - 1, pageSize));
    return new DomainPage<>(assemble(found.getContent()), found.getTotalElements());
  }

  /** 按编号读取约束及其成员。 */
  @Override
  public Optional<AuthorizationRule> findById(long id) {
    return rules.findById(id).map(row -> assemble(List.of(row)).getFirst());
  }

  /** 读取参与当前授权校验的启用规则。 */
  @Override
  public List<AuthorizationRule> findActive() {
    return assemble(rules.findByStatusOrderByIdAsc(ResourceStatus.ACTIVE.name()));
  }

  /** 加载同一授权关系的共现规则。 */
  @Override
  public List<AuthorizationRule> findCooccurrences(Relation relation) {
    return assemble(rules.findByTypeAndRelationOrderByIdAsc(ConstraintType.Type.CO_OCCURRENCE,
        ConstraintType.Relation.valueOf(relation.name())));
  }

  /** 保存规则及其成员关系。 */
  @Override
  public AuthorizationRule save(AuthorizationRule rule) {
    ConstraintRule row = rule.getId() == null ? new ConstraintRule() : rules.findById(rule.getId()).orElseThrow();
    row.setType(ConstraintType.Type.valueOf(rule.getType().name()));
    row.setRelation(ConstraintType.Relation.valueOf(rule.getRelation().name()));
    row.setName(rule.getName());
    row.setStatus(rule.getStatus().name());
    row.setLimit(rule.getLimit());
    rules.save(row);
    Selection selection = new Selection(rule.getMemberIds(), rule.getDependency());
    members.replace(row.getId(), row.getRelation(), selection);
    return toDomain(row, selection);
  }

  /** 删除规则及其成员关系。 */
  @Override
  public void delete(AuthorizationRule rule) {
    members.delete(rule.getId());
    rules.deleteById(rule.getId());
  }

  /** 批量加载规则成员并还原约束聚合。 */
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
