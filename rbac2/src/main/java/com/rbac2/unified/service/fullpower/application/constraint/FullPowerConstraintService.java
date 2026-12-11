package com.rbac2.unified.service.fullpower.application.constraint;

import com.rbac2.unified.service.fullpower.domain.constraint.CooccurrenceAuthorizationGateway.Member;
import com.rbac2.unified.service.fullpower.domain.constraint.CooccurrenceRule;
import com.rbac2.unified.service.fullpower.domain.constraint.CooccurrenceRule.Conflict;
import com.rbac2.unified.service.fullpower.domain.constraint.CooccurrenceRule.Details;
import com.rbac2.unified.service.fullpower.domain.constraint.CooccurrenceRule.Relation;
import com.rbac2.unified.service.fullpower.domain.constraint.CooccurrenceRule.State;
import com.rbac2.unified.service.port.constraint.ConstraintType;
import com.rbac2.unified.service.port.constraint.ConstraintUseCase;
import com.rbac2.unified.service.port.constraint.command.SaveConstraintCommand;
import com.rbac2.unified.service.port.constraint.query.GetConstraintQuery;
import com.rbac2.unified.service.port.constraint.query.ListConstraintsQuery;
import com.rbac2.unified.service.port.constraint.result.ConstraintResult;
import com.rbac2.unified.service.port.constraint.result.ConstraintResult.Subject;
import com.rbac2.unified.service.port.constraint.result.ConstraintResult.Summary;
import com.rbac2.unified.service.port.constraint.result.ConstraintResult.Violation;
import com.rbac2.unified.service.port.shared.result.PageResult;
import com.rbac2.unified.service.shared.ConstraintFailure;
import com.rbac2.unified.service.shared.ManagementFailure;
import com.rbac2.unified.service.shared.SessionUser;
import java.util.List;
import java.util.Optional;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Primary;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import static com.rbac2.unified.service.port.constraint.ConstraintType.Type.CO_OCCURRENCE;
import static com.rbac2.unified.service.shared.ManagementFailure.Reason.FORBIDDEN;

/** 共现管理用例的事务入口，首版向领域对象转发新增、详情与启用。 */
@Service
@Primary
@ConditionalOnProperty(name = "rbac.constraint.fullpower.enabled", havingValue = "true")
public class FullPowerConstraintService implements ConstraintUseCase {
  private static final String ACTIVE = "ACTIVE";
  private static final String DISABLED = "DISABLED";
  private static final String TOTAL_ADMIN = "TOTAL_ADMIN";

  private final ConstraintUseCase baseline;
  private final ConstraintCatalogService catalog;
  private final ConstraintAuditRecorder audit;

  /** 装配当前 Profile 的原有入口和 FullPower 目录。 */
  public FullPowerConstraintService(@Qualifier("baseConstraintUseCase") ConstraintUseCase baseline,
      ConstraintCatalogService catalog, ConstraintAuditRecorder audit) {
    this.baseline = baseline;
    this.catalog = catalog;
    this.audit = audit;
  }

  /** 列表使用当前 Profile 的既有实现。 */
  @Override
  public PageResult<Summary> list(SessionUser actor, ListConstraintsQuery query) {
    return baseline.list(actor, query);
  }

  /** 通过 FullPower 共现对象返回依赖项和前置项。 */
  @Override
  @Transactional(readOnly = true)
  public ConstraintResult get(SessionUser actor, GetConstraintQuery query) {
    requireTotalAdmin(actor);
    return catalog.find(query.id()).map(rule -> toResult(rule.details()))
        .orElseGet(() -> baseline.get(actor, query));
  }

  /** 新增共现由领域对象保存，编辑与其他类型沿用当前 Profile。 */
  @Override
  @Transactional
  public ConstraintResult save(SessionUser actor, Long id, SaveConstraintCommand input) {
    if (id != null || input.type() != CO_OCCURRENCE) {
      return baseline.save(actor, id, input);
    }
    requireTotalAdmin(actor);
    State draft = new State(null, input.name(), Relation.valueOf(input.relation().name()),
        ACTIVE.equals(input.status()), input.dependency());
    try {
      Details saved = catalog.assemble(draft).create();
      State rule = saved.state();
      audit.record(actor, "新增约束", rule.name(), rule.id(), rule.name());
      return toResult(saved);
    } catch (Conflict conflict) {
      throw toFailure(conflict);
    }
  }

  /** 启用共现时在同一事务内检查全部前置项并记录成功。 */
  @Override
  @Transactional
  public ConstraintResult changeStatus(SessionUser actor, long id, String status) {
    if (!ACTIVE.equals(status)) {
      return baseline.changeStatus(actor, id, status);
    }
    requireTotalAdmin(actor);
    Optional<CooccurrenceRule> selected = catalog.findForActivation(id);
    if (selected.isEmpty()) {
      return baseline.changeStatus(actor, id, status);
    }
    try {
      Details enabled = selected.orElseThrow().enable();
      audit.record(actor, "修改约束状态", status, id, enabled.state().name());
      return toResult(enabled);
    } catch (Conflict conflict) {
      throw toFailure(conflict);
    }
  }

  /** 删除使用当前 Profile 的既有实现。 */
  @Override
  public void delete(SessionUser actor, long id) {
    baseline.delete(actor, id);
  }

  private void requireTotalAdmin(SessionUser actor) {
    if (!TOTAL_ADMIN.equals(actor.managementRole())) {
      throw new ManagementFailure(FORBIDDEN, "当前操作仅限总管理员。");
    }
  }

  /** 领域详情转换为三种实现共用的业务结果。 */
  private ConstraintResult toResult(Details details) {
    State rule = details.state();
    return new ConstraintResult(rule.id(), rule.name(), CO_OCCURRENCE, toRelation(rule),
        rule.enabled() ? ACTIVE : DISABLED, null, null, toMember(details.dependent()),
        details.prerequisites().stream().map(this::toMember).toList());
  }

  private ConstraintResult.Member toMember(Member member) {
    return new ConstraintResult.Member(member.id(), member.name(), member.applicationId(), member.applicationName());
  }

  /** 保留每个主体缺少的前置项，沿用现有 409 契约。 */
  private ConstraintFailure toFailure(Conflict conflict) {
    State rule = conflict.getState();
    List<Violation> violations = conflict.getMissing().stream().map(missing -> new Violation(
        rule.id(), rule.name(), CO_OCCURRENCE, toRelation(rule), null, null,
        rule.dependency().dependentMemberId(), missing.memberIds(),
        List.of(new Subject(missing.subjectId(), missing.subjectName())), 0, null, null)).toList();
    return new ConstraintFailure(violations);
  }

  private ConstraintType.Relation toRelation(State rule) {
    return ConstraintType.Relation.valueOf(rule.relation().name());
  }
}
