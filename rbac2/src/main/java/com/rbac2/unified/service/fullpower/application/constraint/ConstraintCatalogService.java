package com.rbac2.unified.service.fullpower.application.constraint;

import static com.rbac2.unified.service.shared.ManagementFailure.Reason.NOT_FOUND;

import com.rbac2.unified.service.fullpower.domain.collaboration.AuthorizationRuleDependencies;
import com.rbac2.unified.service.fullpower.domain.gateway.AuthorizationChanges;
import com.rbac2.unified.service.fullpower.domain.gateway.ConstraintAuthorizationGateway;
import com.rbac2.unified.service.fullpower.domain.model.AuthorizationConstraints;
import com.rbac2.unified.service.fullpower.domain.model.AuthorizationConstraints.Member;
import com.rbac2.unified.service.fullpower.domain.model.AuthorizationConstraints.Page;
import com.rbac2.unified.service.fullpower.domain.model.AuthorizationRule;
import com.rbac2.unified.service.fullpower.domain.model.AuthorizationRule.Details;
import com.rbac2.unified.service.fullpower.domain.model.AuthorizationRule.Relation;
import com.rbac2.unified.service.fullpower.domain.model.AuthorizationRule.Type;
import com.rbac2.unified.service.fullpower.domain.model.ResourceStatus;
import com.rbac2.unified.service.fullpower.domain.repository.AuthorizationRuleRepository;
import com.rbac2.unified.service.port.audit.gateway.OperationLogWriter;
import com.rbac2.unified.service.port.constraint.query.ListConstraintsQuery;
import com.rbac2.unified.service.port.constraint.result.ConstraintResult;
import com.rbac2.unified.service.port.constraint.result.ConstraintResult.Subject;
import com.rbac2.unified.service.port.constraint.result.ConstraintResult.Summary;
import com.rbac2.unified.service.port.constraint.result.ConstraintResult.Usage;
import com.rbac2.unified.service.port.constraint.type.ConstraintType;
import com.rbac2.unified.service.port.shared.result.PageResult;
import com.rbac2.unified.service.shared.Cooccurrence;
import com.rbac2.unified.service.shared.ManagementFailure;
import java.util.List;
import java.util.Map;
import lombok.RequiredArgsConstructor;
import org.springframework.context.annotation.Profile;
import org.springframework.stereotype.Service;

/** 装配规则状态、仓储和授权读取端口。 */
@Service
@RequiredArgsConstructor
@Profile("fullpower")
public class ConstraintCatalogService {
  private final AuthorizationRuleRepository rules;
  private final ConstraintAuthorizationGateway authorization;
  private final AuthorizationChanges changes;
  private final OperationLogWriter audit;

  private AuthorizationRuleDependencies dependencies() {
    return new AuthorizationRuleDependencies(rules, authorization, changes, audit);
  }

  /** 组装授权约束策略。 */
  public AuthorizationConstraints rules() {
    return new AuthorizationConstraints(dependencies());
  }

  /** 绑定待校验的约束配置。 */
  public AuthorizationRule draft(Long id, String name, Type type, Relation relation, String status,
      List<Long> members, Integer limit, Cooccurrence dependency) {
    return AuthorizationRule.create(id, name, type, relation, ResourceStatus.valueOf(status),
        members, limit, dependency, dependencies());
  }

  /** 映射规则查询页。 */
  public PageResult<Summary> toResult(Page page, ListConstraintsQuery query) {
    return new PageResult<>(page.rules().stream().map(this::summary).toList(),
        query.page(), query.pageSize(), page.total());
  }

  private Summary summary(Details details) {
    AuthorizationRule rule = details.state();
    Map<Long, Member> members = details.members();
    return new Summary(rule.id(), rule.name(), type(rule), relation(rule), status(rule),
        dependent(rule, members), prerequisites(rule, members));
  }

  /** 映射约束配置和基数占用分页。 */
  public ConstraintResult toResult(Details details, int page, int pageSize) {
    AuthorizationRule rule = details.state();
    Map<Long, Member> members = details.members();
    List<ConstraintResult.Member> selected = rule.dependency() == null
        ? rule.memberIds().stream().map(members::get).map(this::toMember).toList() : null;
    Usage usage = null;
    if (rule.type() == Type.CARDINALITY) {
      List<Subject> holders = details.holders().stream().skip((long) (page - 1) * pageSize).limit(pageSize)
          .map(subject -> new Subject(subject.id(), subject.name())).toList();
      usage = new Usage(rule.limit(), details.holders().size(),
          new PageResult<>(holders, page, pageSize, details.holders().size()));
    }
    return new ConstraintResult(rule.id(), rule.name(), type(rule), relation(rule), status(rule), selected, usage,
        dependent(rule, members), prerequisites(rule, members));
  }

  private ConstraintResult.Member dependent(AuthorizationRule rule, Map<Long, Member> members) {
    return rule.dependency() == null ? null : toMember(members.get(rule.dependency().dependentMemberId()));
  }

  private List<ConstraintResult.Member> prerequisites(AuthorizationRule rule, Map<Long, Member> members) {
    return rule.dependency() == null ? null : rule.dependency().prerequisiteMemberIds().stream()
        .map(members::get).map(this::toMember).toList();
  }

  private ConstraintResult.Member toMember(Member member) {
    return new ConstraintResult.Member(member.id(), member.name(), member.applicationId(), member.applicationName());
  }

  private ConstraintType.Type type(AuthorizationRule rule) {
    return ConstraintType.Type.valueOf(rule.type().name());
  }

  private ConstraintType.Relation relation(AuthorizationRule rule) {
    return ConstraintType.Relation.valueOf(rule.relation().name());
  }

  private String status(AuthorizationRule rule) {
    return rule.status().name();
  }

  /** 加载规则并装配写入和校验端口。 */
  public AuthorizationRule load(long id) {
    return rules.findById(id).orElseThrow(() -> new ManagementFailure(NOT_FOUND, "约束规则不存在。"))
        .attach(dependencies());
  }

  /** 在授权锁内读取现有配置。 */
  public AuthorizationRule forChange(long id) {
    rules.lockChanges();
    return load(id);
  }

  /** 新增时没有旧配置，编辑时在锁内读取原规则。 */
  public AuthorizationRule forSave(AuthorizationRule draft) {
    rules.lockChanges();
    return draft.id() == null ? draft : load(draft.id());
  }
}
