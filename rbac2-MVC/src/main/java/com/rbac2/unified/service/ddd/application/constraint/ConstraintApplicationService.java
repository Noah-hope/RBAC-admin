package com.rbac2.unified.service.ddd.application.constraint;

import com.rbac2.unified.service.ddd.domain.model.AuthorizationConstraints;
import com.rbac2.unified.service.ddd.domain.model.AuthorizationRule;
import com.rbac2.unified.service.ddd.domain.model.DepartmentTree;
import com.rbac2.unified.service.ddd.domain.model.PermissionCatalog;
import com.rbac2.unified.service.ddd.domain.model.RoleHierarchy;
import com.rbac2.unified.service.ddd.domain.model.User;
import com.rbac2.unified.service.ddd.domain.repository.AuthorizationRuleRepository;
import com.rbac2.unified.service.ddd.domain.repository.BusinessApplicationRepository;
import com.rbac2.unified.service.ddd.domain.repository.DepartmentRepository;
import com.rbac2.unified.service.ddd.domain.repository.PermissionRepository;
import com.rbac2.unified.service.ddd.domain.repository.RoleRepository;
import com.rbac2.unified.service.ddd.domain.repository.UserRepository;
import com.rbac2.unified.service.port.common.Authorization;
import com.rbac2.unified.service.port.common.CurrentIdentityGateway;
import com.rbac2.unified.service.port.common.PageResult;
import com.rbac2.unified.service.port.common.ResourceStatus;
import com.rbac2.unified.service.port.constraint.ConstraintUseCase;
import com.rbac2.unified.service.port.constraint.RuleSpec;
import com.rbac2.unified.service.port.constraint.TargetType;
import com.rbac2.unified.service.port.constraint.command.ConfigureConstraintCommand;
import com.rbac2.unified.service.port.constraint.query.ListConstraintsQuery;
import com.rbac2.unified.service.port.constraint.result.ConstraintResult;
import com.rbac2.unified.service.port.constraint.result.ConstraintResult.Holder;
import com.rbac2.unified.service.port.constraint.result.ConstraintResult.Usage;
import com.rbac2.unified.service.port.error.BusinessException;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.Objects;
import java.util.Set;
import lombok.RequiredArgsConstructor;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** 维护授权规则及其启停状态，组装基数占用和可见持有人。 */
@Service
@Transactional(readOnly = true)
@RequiredArgsConstructor
@ConditionalOnProperty(name = "app.backend-strategy", havingValue = "ddd")
public class ConstraintApplicationService implements ConstraintUseCase {

  private final Authorization authorization;
  private final CurrentIdentityGateway identity;
  private final AuthorizationRuleRepository rules;
  private final RoleRepository roles;
  private final UserRepository users;
  private final DepartmentRepository departments;
  private final PermissionRepository permissions;
  private final BusinessApplicationRepository applications;
  private final AuthorizationConstraints constraints;
  private final List<RuleMapping<?>> mappings;

  /** 按规则名称、关系、类型和状态分页。 */
  @Override
  public PageResult<ConstraintResult> listConstraints(ListConstraintsQuery query) {
    if (!authorization.canAccessApi("listConstraints")) {
      throw BusinessException.forbidden("无权执行该操作");
    }
    String keyword = Objects.toString(query.keyword(), "").toLowerCase(Locale.ROOT);
    List<AuthorizationRule> matches = rules.findAll().stream()
        .filter(rule -> rule.getName().toLowerCase(Locale.ROOT).contains(keyword))
        .filter(rule -> query.targetType() == null || rule.getTargetType() == query.targetType())
        .filter(rule -> query.status() == null || rule.getStatus() == query.status())
        .filter(rule -> query.kind() == null || rule.getKind().equals(query.kind()))
        .sorted(Comparator.comparing(AuthorizationRule::getId)).toList();
    long offset = Math.min(query.page() - 1, matches.size()) * query.pageSize();
    List<ConstraintResult> items = matches.stream().skip(offset).limit(query.pageSize())
        .map(this::toResult).toList();
    return new PageResult<>(query.page(), query.pageSize(), matches.size(), items);
  }

  /** 查询规则详情。 */
  @Override
  public ConstraintResult getConstraint(Long constraintId) {
    if (!authorization.canAccessApi("getConstraint")) {
      throw BusinessException.forbidden("无权执行该操作");
    }
    return toResult(requireRule(constraintId));
  }

  /** 新规则默认启用，在事务提交前校验存量授权。 */
  @Override
  @Transactional
  public ConstraintResult createConstraint(ConfigureConstraintCommand command) {
    if (!authorization.canAccessApi("createConstraint")) {
      throw BusinessException.forbidden("无权执行该操作");
    }
    return saveRule(configuration(command));
  }

  /** 完整替换规则配置，保留标识与启停状态。 */
  @Override
  @Transactional
  public ConstraintResult updateConstraint(Long constraintId, ConfigureConstraintCommand command) {
    if (!authorization.canAccessApi("updateConstraint")) {
      throw BusinessException.forbidden("无权执行该操作");
    }
    AuthorizationRule rule = requireRule(constraintId);
    AuthorizationRule candidate = configuration(command);
    rule.update(candidate.getName(), candidate.getKind(), candidate.getTargetType(),
        candidate.getMaxCount(), candidate.getMembers());
    return saveRule(rule);
  }

  /** 启用前校验现有授权。 */
  @Override
  @Transactional
  public ConstraintResult changeConstraintStatus(Long constraintId, ResourceStatus status) {
    if (!authorization.canAccessApi("changeConstraintStatus")) {
      throw BusinessException.forbidden("无权执行该操作");
    }
    AuthorizationRule rule = requireRule(constraintId);
    rule.changeStatus(status);
    checkAssignments(rule);
    return toResult(rules.save(rule));
  }

  /** 仅允许删除已停用的规则。 */
  @Override
  @Transactional
  public void deleteConstraint(Long constraintId) {
    if (!authorization.canAccessApi("deleteConstraint")) {
      throw BusinessException.forbidden("无权执行该操作");
    }
    AuthorizationRule rule = requireRule(constraintId);
    rule.requireDeletable();
    rules.delete(rule);
  }

  private AuthorizationRule requireRule(Long id) {
    return rules.findById(id).orElseThrow(() -> BusinessException.notFound("约束规则不存在"));
  }

  /** 规则成员先通过配置校验，避免非法配置进入持久化层。 */
  private ConstraintResult saveRule(AuthorizationRule rule) {
    List<AuthorizationRule> proposed = new ArrayList<>(rules.findAll());
    proposed.removeIf(existing -> existing.getId().equals(rule.getId()));
    proposed.add(rule);
    if (rule.getTargetType() == TargetType.UR) {
      RoleHierarchy hierarchy = new RoleHierarchy(roles.findAll());
      rule.getMembers().forEach(member -> hierarchy.require(member.id()));
    } else {
      PermissionCatalog catalog = PermissionCatalog.forApplications(permissions.findAll(), applications.findAll());
      rule.getMembers().forEach(member -> catalog.require(member.id()));
    }
    constraints.validateConfiguration(proposed);
    AuthorizationRule saved = rules.save(rule);
    checkAssignments(saved);
    return toResult(saved);
  }

  /** 在事务内检查存量授权，违规时返回实际规则标识并回滚。 */
  private void checkAssignments(AuthorizationRule rule) {
    if (!rule.isActive()) {
      return;
    }
    if (rule.getTargetType() == TargetType.UR) {
      RoleHierarchy hierarchy = new RoleHierarchy(roles.findAll());
      constraints.requireValidUserRoles(List.of(rule), users.findAll(), hierarchy);
    } else {
      PermissionCatalog catalog = PermissionCatalog.forApplications(permissions.findAll(), applications.findAll());
      constraints.requireValidRolePermissions(List.of(rule), roles.findAll(), catalog);
    }
  }

  private AuthorizationRule configuration(ConfigureConstraintCommand command) {
    RuleMapping<?> mapping = mappings.stream().filter(item -> item.type().isInstance(command.rule()))
        .findFirst().orElseThrow(() -> BusinessException.invalidInput("未注册的约束类型"));
    return createRule(mapping, command);
  }

  private <T extends RuleSpec> AuthorizationRule createRule(RuleMapping<T> mapping, ConfigureConstraintCommand command) {
    return mapping.create(command.name(), command.targetType(), mapping.type().cast(command.rule()));
  }

  private ConstraintResult toResult(AuthorizationRule rule) {
    RuleSpec spec = mappings.stream().filter(item -> item.kind().equals(rule.getKind()))
        .findFirst().orElseThrow(() -> BusinessException.invalidInput("未注册的约束类型")).read(rule);
    Usage usage = spec instanceof RuleSpec.Cardinality limit ? usage(rule.getTargetType(), limit.memberId()) : null;
    return new ConstraintResult(rule.getId(), rule.getStatus(), rule.getName(), rule.getTargetType(), spec, usage);
  }

  /** 权限按直接授权的角色计数，角色按有效持有的用户去重，范围外用户只计数。 */
  private Usage usage(TargetType type, Long memberId) {
    if (type == TargetType.RP) {
      List<Holder> holders = roles.findAll().stream().filter(role -> role.getPermissionIds().contains(memberId))
          .map(role -> new Holder(role.getId(), role.getName())).toList();
      return new Usage(holders.size(), holders);
    }
    User manager = users.findById(identity.currentIdentity().userId())
        .orElseThrow(() -> BusinessException.unauthenticated("用户不存在"));
    Set<Long> scope = new DepartmentTree(departments.findAll()).subtreeOf(manager.getDepartmentId());
    RoleHierarchy hierarchy = new RoleHierarchy(roles.findAll());
    List<User> all = users.findAll().stream().filter(User::isActive)
        .filter(user -> hierarchy.effectiveRoles(user.getRoleIds()).contains(memberId)).toList();
    List<Holder> visible = all.stream().filter(user -> scope.contains(user.getDepartmentId()))
        .map(user -> new Holder(user.getId(), user.getName())).toList();
    return new Usage(all.size(), visible);
  }
}
