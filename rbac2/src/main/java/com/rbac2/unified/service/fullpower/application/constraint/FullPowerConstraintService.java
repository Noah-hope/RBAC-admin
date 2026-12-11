package com.rbac2.unified.service.fullpower.application.constraint;

import com.rbac2.unified.service.fullpower.domain.constraint.AuthorizationRule.Conflict;
import com.rbac2.unified.service.fullpower.domain.constraint.AuthorizationRule.Details;
import com.rbac2.unified.service.fullpower.domain.constraint.AuthorizationRule.Relation;
import com.rbac2.unified.service.fullpower.domain.constraint.AuthorizationRule.State;
import com.rbac2.unified.service.fullpower.domain.constraint.AuthorizationRule.Type;
import com.rbac2.unified.service.fullpower.domain.constraint.AuthorizationRuleRepository.RulePage;
import com.rbac2.unified.service.fullpower.domain.constraint.ConstraintAuthorizationGateway.Member;
import com.rbac2.unified.service.port.audit.gateway.OperationLogWriter;
import com.rbac2.unified.service.port.audit.gateway.OperationLogWriter.Target;
import com.rbac2.unified.service.port.constraint.ConstraintType;
import com.rbac2.unified.service.port.constraint.ConstraintUseCase;
import com.rbac2.unified.service.port.constraint.command.SaveConstraintCommand;
import com.rbac2.unified.service.port.constraint.query.GetConstraintQuery;
import com.rbac2.unified.service.port.constraint.query.ListConstraintsQuery;
import com.rbac2.unified.service.port.constraint.result.ConstraintResult;
import com.rbac2.unified.service.port.constraint.result.ConstraintResult.Subject;
import com.rbac2.unified.service.port.constraint.result.ConstraintResult.Summary;
import com.rbac2.unified.service.port.constraint.result.ConstraintResult.Usage;
import com.rbac2.unified.service.port.constraint.result.ConstraintResult.Violation;
import com.rbac2.unified.service.port.shared.result.PageResult;
import com.rbac2.unified.service.shared.ConstraintFailure;
import com.rbac2.unified.service.shared.ManagementFailure;
import com.rbac2.unified.service.shared.SessionUser;
import java.util.List;
import java.util.Map;
import java.util.function.Supplier;
import lombok.RequiredArgsConstructor;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Primary;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import static com.rbac2.unified.service.shared.ManagementFailure.Reason.FORBIDDEN;

/** 授权约束管理的事务入口，转换共享契约并与成功操作一起提交审计。 */
@Service
@Primary
@RequiredArgsConstructor
@ConditionalOnProperty(name = "rbac.constraint.fullpower.enabled", havingValue = "true")
public class FullPowerConstraintService implements ConstraintUseCase {
  private static final String ACTIVE = "ACTIVE";
  private static final String DISABLED = "DISABLED";
  private static final int DEFAULT_PAGE_SIZE = 20;

  private final ConstraintCatalogService catalog;
  private final OperationLogWriter audit;

  /** 分页读取已配置规则。 */
  @Override
  @Transactional(readOnly = true)
  public PageResult<Summary> list(SessionUser actor, ListConstraintsQuery query) {
    requireTotalAdmin(actor);
    RulePage result = catalog.search(query.type() == null ? null : Type.valueOf(query.type().name()),
        query.relation() == null ? null : Relation.valueOf(query.relation().name()),
        query.status() == null ? null : ACTIVE.equals(query.status()), query.page(), query.pageSize());
    return new PageResult<>(result.rules().stream().map(this::summary).toList(),
        query.page(), query.pageSize(), result.total());
  }

  /** 返回规则详情及基数占用分页。 */
  @Override
  @Transactional(readOnly = true)
  public ConstraintResult get(SessionUser actor, GetConstraintQuery query) {
    requireTotalAdmin(actor);
    return toResult(catalog.find(query.id()).details(), query.page(), query.pageSize());
  }

  /** 新增或更新约束配置。 */
  @Override
  @Transactional
  public ConstraintResult save(SessionUser actor, Long id, SaveConstraintCommand input) {
    requireTotalAdmin(actor);
    State draft = new State(id, input.name(), Type.valueOf(input.type().name()), Relation.valueOf(input.relation().name()),
        ACTIVE.equals(input.status()), input.memberIds(), input.limit(), input.dependency());
    Details saved = execute(() -> catalog.forChange(id, draft).configure(draft));
    State rule = saved.state();
    audit.recordGlobal(actor, id == null ? "新增约束" : "编辑约束", rule.name(),
        new Target("CONSTRAINT", rule.id(), rule.name()));
    return toResult(saved, 1, DEFAULT_PAGE_SIZE);
  }

  /** 校验状态变更并记录成功审计。 */
  @Override
  @Transactional
  public ConstraintResult changeStatus(SessionUser actor, long id, String status) {
    requireTotalAdmin(actor);
    Details updated = execute(() -> catalog.forChange(id, null).changeStatus(ACTIVE.equals(status)));
    audit.recordGlobal(actor, "修改约束状态", status, new Target("CONSTRAINT", id, updated.state().name()));
    return toResult(updated, 1, DEFAULT_PAGE_SIZE);
  }

  /** 删除配置以及对角色或权限的成员引用。 */
  @Override
  @Transactional
  public void delete(SessionUser actor, long id) {
    requireTotalAdmin(actor);
    String removedName = catalog.forChange(id, null).remove();
    audit.recordGlobal(actor, "删除约束", removedName, new Target("CONSTRAINT", id, removedName));
  }

  private Summary summary(State rule) {
    Map<Long, Member> members = rule.dependency() == null ? Map.of() : catalog.members(rule);
    return new Summary(rule.id(), rule.name(), type(rule), relation(rule), status(rule),
        dependent(rule, members), prerequisites(rule, members));
  }

  private ConstraintResult toResult(Details details, int page, int pageSize) {
    State rule = details.state();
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

  private ConstraintResult.Member dependent(State rule, Map<Long, Member> members) {
    return rule.dependency() == null ? null : toMember(members.get(rule.dependency().dependentMemberId()));
  }

  private List<ConstraintResult.Member> prerequisites(State rule, Map<Long, Member> members) {
    return rule.dependency() == null ? null : rule.dependency().prerequisiteMemberIds().stream()
        .map(members::get).map(this::toMember).toList();
  }

  private ConstraintResult.Member toMember(Member member) {
    return new ConstraintResult.Member(member.id(), member.name(), member.applicationId(), member.applicationName());
  }

  private Details execute(Supplier<Details> change) {
    try {
      return change.get();
    } catch (Conflict conflict) {
      State rule = conflict.getState();
      List<Violation> violations = conflict.getViolations().stream()
          .map(violation -> AuthorizationConstraintChecks.toResult(rule, violation, null)).toList();
      throw new ConstraintFailure(violations);
    }
  }

  private void requireTotalAdmin(SessionUser actor) {
    if (!"TOTAL_ADMIN".equals(actor.managementRole())) {
      throw new ManagementFailure(FORBIDDEN, "当前操作仅限总管理员。");
    }
  }

  private ConstraintType.Type type(State rule) {
    return ConstraintType.Type.valueOf(rule.type().name());
  }

  private ConstraintType.Relation relation(State rule) {
    return ConstraintType.Relation.valueOf(rule.relation().name());
  }

  private String status(State rule) {
    return rule.enabled() ? ACTIVE : DISABLED;
  }
}
