package com.rbac2.unified.service.fullpower.application.constraint;

import com.rbac2.unified.service.fullpower.domain.collaboration.AuthorizationRuleDependencies;
import com.rbac2.unified.service.fullpower.domain.model.AuthorizationRule;
import com.rbac2.unified.service.fullpower.domain.model.DepartmentTree;
import com.rbac2.unified.service.fullpower.domain.model.Role;
import com.rbac2.unified.service.fullpower.domain.model.User;
import com.rbac2.unified.service.fullpower.domain.repository.DepartmentRepository;
import com.rbac2.unified.service.port.common.CurrentIdentityGateway;
import com.rbac2.unified.service.port.common.PageResult;
import com.rbac2.unified.service.port.constraint.RuleSpec;
import com.rbac2.unified.service.port.constraint.TargetType;
import com.rbac2.unified.service.port.constraint.command.ConfigureConstraintCommand;
import com.rbac2.unified.service.port.constraint.query.ListConstraintsQuery;
import com.rbac2.unified.service.port.constraint.result.ConstraintResult;
import com.rbac2.unified.service.port.constraint.result.ConstraintResult.Holder;
import com.rbac2.unified.service.port.constraint.result.ConstraintResult.Usage;
import com.rbac2.unified.service.port.error.BusinessException;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.Objects;
import java.util.Set;
import lombok.RequiredArgsConstructor;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Service;

/** 装配授权规则，转换策略参数并查询基数占用。 */
@Service
@RequiredArgsConstructor
@ConditionalOnProperty(name = "app.backend-strategy", havingValue = "fullpower")
public class ConstraintCatalogService {

  private final AuthorizationRuleDependencies dependencies;
  private final CurrentIdentityGateway identity;
  private final DepartmentRepository departments;
  private final List<RuleMapping<?>> mappings;

  /** 查询约束规则详情，向调用方返回只读结果。 */
  public ConstraintResult getConstraint(Long constraintId) {
    return toResult(load(constraintId));
  }

  /** 加载约束规则并装配协作者。 */
  public AuthorizationRule load(Long constraintId) {
    return dependencies.rules().findById(constraintId)
        .orElseThrow(() -> BusinessException.notFound("约束规则不存在"))
        .attach(dependencies);
  }

  /** 按策略组装新规则，由规则校验配置和存量授权。 */
  public AuthorizationRule createConstraint(ConfigureConstraintCommand command) {
    return configuration(command).attach(dependencies).saveConfiguration();
  }

  /** 按名称、关系、状态和类型筛选。 */
  public PageResult<ConstraintResult> listConstraints(ListConstraintsQuery query) {
    String keyword = Objects.toString(query.keyword(), "").toLowerCase(Locale.ROOT);
    List<AuthorizationRule> matches = dependencies.rules().findAll().stream()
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

  /** 根据已注册的策略映射组装候选规则。 */
  public AuthorizationRule configuration(ConfigureConstraintCommand command) {
    RuleMapping<?> mapping = mappings.stream().filter(item -> item.type().isInstance(command.rule()))
        .findFirst().orElseThrow(() -> BusinessException.invalidInput("未注册的约束类型"));
    return createRule(mapping, command);
  }

  private <T extends RuleSpec> AuthorizationRule createRule(RuleMapping<T> mapping, ConfigureConstraintCommand command) {
    return mapping.create(command.name(), command.targetType(), mapping.type().cast(command.rule()));
  }

  /** 返回规则配置和基数占用。 */
  public ConstraintResult toResult(AuthorizationRule rule) {
    RuleSpec spec = mappings.stream().filter(item -> item.kind().equals(rule.getKind()))
        .findFirst().orElseThrow(() -> BusinessException.invalidInput("未注册的约束类型")).read(rule);
    Usage usage = spec instanceof RuleSpec.Cardinality ? usage(rule) : null;
    return new ConstraintResult(rule.getId(), rule.getStatus(), rule.getName(), rule.getTargetType(), spec, usage);
  }

  /** 按领域层给出的持有人组装明细，范围外用户仅计入总数。 */
  private Usage usage(AuthorizationRule rule) {
    List<Role> roles = dependencies.roles().findAll();
    if (rule.getTargetType() == TargetType.RP) {
      Set<Long> ids = dependencies.constraints().cardinalityHolders(rule, List.of(), roles);
      List<Holder> holders = roles.stream().filter(role -> ids.contains(role.getId()))
          .map(role -> new Holder(role.getId(), role.getName())).toList();
      return new Usage(ids.size(), holders);
    }
    User manager = dependencies.users().findById(identity.currentIdentity().userId())
        .orElseThrow(() -> BusinessException.unauthenticated("用户不存在"));
    Set<Long> scope = new DepartmentTree(departments.findAll()).subtreeOf(manager.getDepartmentId());
    List<User> users = dependencies.users().findAll();
    Set<Long> ids = dependencies.constraints().cardinalityHolders(rule, users, roles);
    List<Holder> visible = users.stream().filter(user -> ids.contains(user.getId()))
        .filter(user -> scope.contains(user.getDepartmentId()))
        .map(user -> new Holder(user.getId(), user.getName())).toList();
    return new Usage(ids.size(), visible);
  }
}
