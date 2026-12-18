package com.rbac2.unified.service.structured.constraint;

import com.rbac2.unified.infrastructure.persistence.entity.ConstraintMemberEntity.MemberKind;
import com.rbac2.unified.infrastructure.persistence.entity.ConstraintMemberEntity;
import com.rbac2.unified.infrastructure.persistence.entity.ConstraintRuleEntity;
import com.rbac2.unified.infrastructure.persistence.entity.UserEntity;
import com.rbac2.unified.infrastructure.persistence.repository.ConstraintMemberJpaRepository;
import com.rbac2.unified.infrastructure.persistence.repository.ConstraintRuleJpaRepository;
import com.rbac2.unified.infrastructure.persistence.repository.PermissionJpaRepository;
import com.rbac2.unified.infrastructure.persistence.repository.RoleJpaRepository;
import com.rbac2.unified.infrastructure.persistence.repository.UserJpaRepository;
import com.rbac2.unified.infrastructure.security.ProtectedData;
import com.rbac2.unified.service.port.common.Authorization;
import com.rbac2.unified.service.port.common.CurrentIdentityGateway;
import com.rbac2.unified.service.port.common.PageResult;
import com.rbac2.unified.service.port.common.ResourceStatus;
import com.rbac2.unified.service.port.constraint.ConstraintUseCase;
import com.rbac2.unified.service.port.constraint.RuleSpec;
import com.rbac2.unified.service.port.constraint.TargetType;
import com.rbac2.unified.service.port.constraint.command.ConfigureConstraintCommand;
import com.rbac2.unified.service.port.constraint.query.ListConstraintsQuery;
import com.rbac2.unified.service.port.constraint.result.ConstraintResult.Holder;
import com.rbac2.unified.service.port.constraint.result.ConstraintResult.Usage;
import com.rbac2.unified.service.port.constraint.result.ConstraintResult;
import com.rbac2.unified.service.port.error.BusinessException;
import com.rbac2.unified.service.structured.common.StructuredPages;
import com.rbac2.unified.service.structured.constraint.policy.ConstraintPolicy.Configuration;
import com.rbac2.unified.service.structured.constraint.policy.ConstraintPolicy;
import com.rbac2.unified.service.structured.department.DepartmentScope;
import com.rbac2.unified.service.structured.role.StructuredGrants;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;
import lombok.RequiredArgsConstructor;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** 管理 UR 和 RP 约束，启用规则前校验存量授权。 */
@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
@ConditionalOnProperty(name = "app.backend-strategy", havingValue = "structured", matchIfMissing = true)
public class StructuredConstraintService implements ConstraintUseCase {
  private final Authorization authorization;
  private final ConstraintRuleJpaRepository rules;
  private final ConstraintMemberJpaRepository members;
  private final RoleJpaRepository roles;
  private final PermissionJpaRepository permissions;
  private final UserJpaRepository users;
  private final ProtectedData protection;
  private final DepartmentScope departments;
  private final CurrentIdentityGateway identity;
  private final StructuredGrants grants;
  private final StructuredConstraints constraints;

  /** 按条件分页查询规则，基数规则同时返回名额占用情况。 */
  @Override
  public PageResult<ConstraintResult> listConstraints(ListConstraintsQuery query) {
    if (!authorization.canAccessApi("listConstraints")) {
      throw BusinessException.forbidden("无权执行该操作");
    }
    List<ConstraintRuleEntity> filtered = rules.findAll().stream()
        .filter(rule -> StructuredPages.matches(query.keyword(), rule.getName()))
        .filter(rule -> query.targetType() == null || query.targetType() == rule.getTargetType())
        .filter(rule -> query.status() == null || query.status() == rule.getStatus())
        .filter(rule -> query.kind() == null || query.kind().equals(rule.getKind()))
        .sorted(Comparator.comparing(ConstraintRuleEntity::getId)).toList();
    PageResult<ConstraintRuleEntity> page = StructuredPages.page(filtered, query.page(), query.pageSize());
    Map<Long, List<ConstraintMemberEntity>> grouped = members.findByRuleIdIn(
        page.items().stream().map(ConstraintRuleEntity::getId).toList()).stream()
        .collect(Collectors.groupingBy(ConstraintMemberEntity::getRuleId));
    UsageLookup usage = new UsageLookup();
    return new PageResult<>(page.page(), page.pageSize(), page.total(), page.items().stream()
        .map(rule -> usage.toResult(rule, grouped.get(rule.getId()))).toList());
  }

  /** 新增约束默认启用，校验现有授权。 */
  @Override
  @Transactional
  public ConstraintResult createConstraint(ConfigureConstraintCommand command) {
    if (!authorization.canAccessApi("createConstraint")) {
      throw BusinessException.forbidden("无权执行该操作");
    }
    ConstraintRuleEntity rule = new ConstraintRuleEntity();
    rule.setStatus(ResourceStatus.ACTIVE);
    return saveConstraint(rule, command);
  }

  /** 查看单条规则及其成员。 */
  @Override
  public ConstraintResult getConstraint(Long constraintId) {
    if (!authorization.canAccessApi("getConstraint")) {
      throw BusinessException.forbidden("无权执行该操作");
    }
    return toResult(requireConstraint(constraintId));
  }

  /** 更新规则及成员，保留当前启停状态。 */
  @Override
  @Transactional
  public ConstraintResult updateConstraint(Long constraintId, ConfigureConstraintCommand command) {
    if (!authorization.canAccessApi("updateConstraint")) {
      throw BusinessException.forbidden("无权执行该操作");
    }
    return saveConstraint(requireConstraint(constraintId), command);
  }

  /** 删除已停用的规则及其全部成员。 */
  @Override
  @Transactional
  public void deleteConstraint(Long constraintId) {
    if (!authorization.canAccessApi("deleteConstraint")) {
      throw BusinessException.forbidden("无权执行该操作");
    }
    ConstraintRuleEntity rule = requireConstraint(constraintId);
    if (rule.getStatus() == ResourceStatus.ACTIVE) {
      throw BusinessException.conflict("请先停用约束规则");
    }
    members.deleteAll(members.findByRuleIdIn(List.of(constraintId)));
    rules.delete(rule);
  }

  /** 启用规则时检查现有授权，违规时回滚状态变更。 */
  @Override
  @Transactional
  public ConstraintResult changeConstraintStatus(Long constraintId, ResourceStatus status) {
    if (!authorization.canAccessApi("changeConstraintStatus")) {
      throw BusinessException.forbidden("无权执行该操作");
    }
    ConstraintRuleEntity rule = requireConstraint(constraintId);
    rule.setStatus(status);
    if (status == ResourceStatus.ACTIVE) {
      validateExistingAssignments(rule.getTargetType());
    }
    return toResult(rule);
  }

  /** 只校验该规则适用的授权关系。 */
  private void validateExistingAssignments(TargetType targetType) {
    if (targetType == TargetType.UR) {
      constraints.validateUserRoles();
    } else {
      constraints.validateRolePermissions();
    }
  }

  private ConstraintRuleEntity requireConstraint(Long constraintId) {
    return rules.findById(constraintId).orElseThrow(() -> BusinessException.notFound("约束规则不存在"));
  }

  /** 策略负责配置差异，规则和成员在同一个事务中更新。 */
  private ConstraintResult saveConstraint(ConstraintRuleEntity rule, ConfigureConstraintCommand command) {
    ConstraintPolicy policy = constraints.resolvePolicy(command.rule());
    Configuration configuration = policy.encode(command.rule());
    validateMembers(command.targetType(), configuration.members().keySet());
    policy.validateConfiguration(rule.getId(), command.targetType(), command.rule());

    rule.setName(command.name());
    rule.setTargetType(command.targetType());
    rule.setKind(policy.kind());
    rule.setMaxCount(configuration.maxCount());
    ConstraintRuleEntity saved = rules.save(rule);
    replaceMembers(saved.getId(), configuration.members());
    if (saved.getStatus() == ResourceStatus.ACTIVE) {
      validateExistingAssignments(saved.getTargetType());
    }
    return toResult(saved);
  }

  /** UR 成员引用角色，RP 成员引用权限。 */
  private void validateMembers(TargetType targetType, Set<Long> memberIds) {
    int found = targetType == TargetType.UR ? roles.findAllById(memberIds).size()
        : permissions.findAllById(memberIds).size();
    if (found != memberIds.size()) {
      throw BusinessException.notFound("约束成员不存在");
    }
  }

  /** 保留未变成员，切换策略或共现方向时同步更新成员用途。 */
  private void replaceMembers(Long constraintId, Map<Long, MemberKind> desired) {
    Map<Long, MemberKind> additions = new HashMap<>(desired);
    for (ConstraintMemberEntity member : members.findByRuleIdIn(List.of(constraintId))) {
      MemberKind kind = additions.remove(member.getMemberId());
      if (kind == null) {
        members.delete(member);
      } else if (member.getMemberKind() != kind) {
        member.setMemberKind(kind);
      }
    }
    additions.forEach((memberId, kind) -> members.save(new ConstraintMemberEntity(constraintId, memberId, kind)));
  }

  private ConstraintResult toResult(ConstraintRuleEntity rule) {
    return new UsageLookup().toResult(rule, members.findByRuleIdIn(List.of(rule.getId())));
  }

  /** 同一次分页查询内，每种关系仅计算一次持有情况。 */
  private class UsageLookup {
    private final Map<TargetType, Map<Long, Set<Long>>> assignments = new HashMap<>();
    private Set<Long> scope;

    ConstraintResult toResult(ConstraintRuleEntity rule, List<ConstraintMemberEntity> group) {
      ConstraintPolicy policy = constraints.resolvePolicy(rule);
      RuleSpec spec = policy.decode(rule, group);
      Usage usage = policy.usage(spec, id -> usage(rule.getTargetType(), id));
      return new ConstraintResult(rule.getId(), rule.getStatus(), rule.getName(), rule.getTargetType(), spec, usage);
    }

    /** 按关系获取持有人，总数覆盖全局，用户明细仅限管理范围。 */
    private Usage usage(TargetType target, Long memberId) {
      Map<Long, Set<Long>> all = assignments.computeIfAbsent(target, type -> type == TargetType.UR
          ? grants.effectiveRoles(constraints.activeUserRoleAssignments()) : grants.directPermissionsByRole());
      List<Long> ids = all.entrySet().stream().filter(entry -> entry.getValue().contains(memberId))
          .map(Map.Entry::getKey).toList();
      if (target == TargetType.RP) {
        return new Usage(ids.size(), roles.findAllById(ids).stream()
            .map(role -> new Holder(role.getId(), role.getName())).toList());
      }
      if (scope == null) {
        UserEntity actor = users.findById(identity.currentIdentity().userId()).orElseThrow();
        scope = departments.subtree(actor.getDepartmentId());
      }
      return new Usage(ids.size(), users.findAllById(ids).stream()
          .filter(user -> scope.contains(user.getDepartmentId()))
          .map(user -> new Holder(user.getId(), protection.decrypt(user.getNameCiphertext()))).toList());
    }
  }
}
