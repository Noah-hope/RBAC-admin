package com.rbac2.unified.infrastructure.persistence.adapter.fullpower;

import com.rbac2.unified.infrastructure.persistence.entity.ConstraintMemberEntity;
import com.rbac2.unified.infrastructure.persistence.entity.ConstraintRuleEntity;
import com.rbac2.unified.infrastructure.persistence.repository.ConstraintMemberJpaRepository;
import com.rbac2.unified.infrastructure.persistence.repository.ConstraintRuleJpaRepository;
import com.rbac2.unified.service.fullpower.domain.model.AuthorizationRule;
import com.rbac2.unified.service.fullpower.domain.repository.AuthorizationRuleRepository;
import com.rbac2.unified.service.port.constraint.TargetType;
import com.rbac2.unified.service.port.error.BusinessException;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.stream.Collectors;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Repository;
import org.springframework.transaction.annotation.Transactional;

/** 授权规则聚合与共享数据表之间的转换。 */
@Repository("fullpowerAuthorizationRuleRepository")
@RequiredArgsConstructor
public class JpaAuthorizationRuleRepositoryAdapter implements AuthorizationRuleRepository {
  private final ConstraintRuleJpaRepository constraintRule;
  private final ConstraintMemberJpaRepository constraintMember;

  @Override
  public Optional<AuthorizationRule> findById(Long id) {
    return constraintRule.findById(id).map(this::restore);
  }

  @Override
  public List<AuthorizationRule> findAll() {
    List<ConstraintRuleEntity> values = constraintRule.findAll();
    if (values.isEmpty()) {
      return List.of();
    }
    List<Long> ids = values.stream().map(ConstraintRuleEntity::getId).toList();
    Map<Long, Set<AuthorizationRule.Member>> members = constraintMember.findByRuleIdIn(ids).stream()
        .collect(Collectors.groupingBy(ConstraintMemberEntity::getRuleId,
            Collectors.mapping(this::member, Collectors.toSet())));
    return values.stream().map(row -> restore(row,
        members.getOrDefault(row.getId(), Set.of()))).toList();
  }

  @Override
  public boolean references(TargetType type, Long memberId) {
    return constraintMember.existsReference(type, memberId);
  }

  private AuthorizationRule restore(ConstraintRuleEntity row) {
    return restore(row,
        constraintMember.findByRuleIdIn(List.of(row.getId())).stream()
            .map(this::member).collect(Collectors.toSet()));
  }

  private AuthorizationRule.Member member(ConstraintMemberEntity item) {
    return new AuthorizationRule.Member(item.getMemberId(),
        AuthorizationRule.MemberKind.valueOf(item.getMemberKind().name()));
  }

  private AuthorizationRule restore(ConstraintRuleEntity row, Set<AuthorizationRule.Member> members) {
    return AuthorizationRule.restore(
        row.getId(),
        row.getName(),
        row.getKind(),
        row.getTargetType(),
        row.getStatus(),
        row.getMaxCount(),
        members);
  }

  @Override
  @Transactional
  public AuthorizationRule save(AuthorizationRule value) {
    ConstraintRuleEntity row = value.getId() == null ? new ConstraintRuleEntity() : constraintRule.findById(value.getId())
        .orElseThrow(() -> BusinessException.notFound("授权规则不存在"));
    AuthorizationRule previous = value.getId() == null ? null : restore(row);
    row.setName(value.getName());
    row.setKind(value.getKind());
    row.setTargetType(value.getTargetType());
    row.setStatus(value.getStatus());
    row.setMaxCount(value.getMaxCount());
    constraintRule.save(row);
    syncMembers(row.getId(), previous == null ? Set.of() : previous.getMembers(), value.getMembers());
    return restore(row);
  }

  private void syncMembers(Long id, Set<AuthorizationRule.Member> before, Set<AuthorizationRule.Member> after) {
    Set<Long> retained = after.stream().map(AuthorizationRule.Member::id).collect(Collectors.toSet());
    before.stream().filter(m -> !retained.contains(m.id()))
        .forEach(m -> constraintMember.deleteById(new ConstraintMemberEntity.Key(id, m.id())));
    after.stream().filter(m -> !before.contains(m)).forEach(m ->
        constraintMember.save(new ConstraintMemberEntity(id, m.id(),
            ConstraintMemberEntity.MemberKind.valueOf(m.kind().name()))));
  }

  @Override
  @Transactional
  public void delete(AuthorizationRule value) {
    syncMembers(value.getId(), value.getMembers(), Set.of());
    constraintRule.deleteById(value.getId());
  }
}
