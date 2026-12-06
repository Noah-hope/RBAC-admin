package com.rbac.rbac1unified.service.ddd.data;

import com.rbac.rbac1unified.entity.ConstraintMember;
import com.rbac.rbac1unified.entity.ConstraintRule;
import com.rbac.rbac1unified.mapper.ApplicationMapper;
import com.rbac.rbac1unified.mapper.ConstraintMemberMapper;
import com.rbac.rbac1unified.mapper.ConstraintRuleMapper;
import com.rbac.rbac1unified.service.ddd.domain.app.BusinessApplication;
import com.rbac.rbac1unified.service.ddd.domain.constraint.AuthorizationRule;
import com.rbac.rbac1unified.service.ddd.domain.constraint.AuthorizationRule.Relation;
import com.rbac.rbac1unified.service.ddd.domain.constraint.AuthorizationRule.Type;
import com.rbac.rbac1unified.service.ddd.domain.constraint.AuthorizationRuleRepository;
import com.rbac.rbac1unified.service.ddd.domain.shared.DomainPage;
import com.rbac.rbac1unified.service.ddd.domain.shared.ResourceStatus;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.stream.Collectors;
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
  private final ConstraintMemberMapper members;

  @Override
  public void lockChanges() {
    applications.findByCodeForUpdate(BusinessApplication.PERMISSION_CENTER).orElseThrow();
  }

  @Override
  public DomainPage<AuthorizationRule> search(Type type, Relation relation, ResourceStatus status, int page, int pageSize) {
    Page<ConstraintRule> found = rules.search(type == null ? null : ConstraintRule.Type.valueOf(type.name()),
        relation == null ? null : ConstraintRule.Relation.valueOf(relation.name()),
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
  public AuthorizationRule save(AuthorizationRule rule) {
    ConstraintRule row = rule.id() == null ? new ConstraintRule() : rules.findById(rule.id()).orElseThrow();
    row.setType(ConstraintRule.Type.valueOf(rule.type().name()));
    row.setRelation(ConstraintRule.Relation.valueOf(rule.relation().name()));
    row.setName(rule.name());
    row.setStatus(rule.status().name());
    row.setLimit(rule.limit());
    rules.save(row);
    List<ConstraintMember> previous = members.findByConstraintIdOrderByIdAsc(row.getId());
    boolean roleMembers = rule.relation() == Relation.USER_ROLE;
    List<ConstraintMember> retained = previous.stream().filter(member ->
        roleMembers == (member.getRoleId() != null) && rule.memberIds().contains(member.memberId())).toList();
    members.deleteAll(previous.stream().filter(member -> !retained.contains(member)).toList());
    List<Long> existingIds = retained.stream().map(ConstraintMember::memberId).toList();
    for (Long id : rule.memberIds()) {
      if (existingIds.contains(id)) {
        continue;
      }
      ConstraintMember member = new ConstraintMember();
      member.setConstraintId(row.getId());
      member.setRoleId(roleMembers ? id : null);
      member.setPermissionId(roleMembers ? null : id);
      members.save(member);
    }
    return toDomain(row, rule.memberIds());
  }

  @Override
  public void delete(AuthorizationRule rule) {
    members.deleteAll(members.findByConstraintIdOrderByIdAsc(rule.id()));
    rules.deleteById(rule.id());
  }

  private List<AuthorizationRule> assemble(List<ConstraintRule> rows) {
    if (rows.isEmpty()) {
      return List.of();
    }
    Map<Long, List<Long>> ids = members.findByConstraintIdInOrderByIdAsc(rows.stream().map(ConstraintRule::getId).toList())
        .stream().collect(Collectors.groupingBy(ConstraintMember::getConstraintId,
            Collectors.mapping(ConstraintMember::memberId, Collectors.toList())));
    return rows.stream().map(row -> toDomain(row, ids.getOrDefault(row.getId(), List.of()))).toList();
  }

  private AuthorizationRule toDomain(ConstraintRule row, List<Long> ids) {
    return new AuthorizationRule(row.getId(), row.getName(), Type.valueOf(row.getType().name()),
        Relation.valueOf(row.getRelation().name()), ResourceStatus.valueOf(row.getStatus()), ids, row.getLimit());
  }
}
