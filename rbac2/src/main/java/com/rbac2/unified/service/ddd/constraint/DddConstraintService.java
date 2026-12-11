package com.rbac2.unified.service.ddd.constraint;

import com.rbac2.unified.service.ddd.application.constraint.ConstraintApplicationService;
import com.rbac2.unified.service.ddd.application.constraint.ConstraintApplicationService.Details;
import com.rbac2.unified.service.ddd.application.constraint.ConstraintApplicationService.Member;
import com.rbac2.unified.service.ddd.application.constraint.RuleConflict.VisibleViolation;
import com.rbac2.unified.service.ddd.domain.constraint.AuthorizationRule;
import com.rbac2.unified.service.ddd.domain.shared.DomainPage;
import com.rbac2.unified.service.ddd.domain.shared.ResourceStatus;
import com.rbac2.unified.service.port.constraint.ConstraintType.Relation;
import com.rbac2.unified.service.port.constraint.ConstraintType.Type;
import com.rbac2.unified.service.port.constraint.ConstraintUseCase;
import com.rbac2.unified.service.port.constraint.command.SaveConstraintCommand;
import com.rbac2.unified.service.port.constraint.query.GetConstraintQuery;
import com.rbac2.unified.service.port.constraint.query.ListConstraintsQuery;
import com.rbac2.unified.service.port.constraint.result.ConstraintResult;
import com.rbac2.unified.service.port.shared.result.PageResult;
import com.rbac2.unified.service.shared.SessionUser;
import java.util.List;
import lombok.RequiredArgsConstructor;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.context.annotation.Profile;
import org.springframework.stereotype.Service;
import static com.rbac2.unified.service.ddd.shared.DddBoundary.call;
import static com.rbac2.unified.service.ddd.shared.DddBoundary.operator;
import static com.rbac2.unified.service.ddd.shared.DddBoundary.run;

/** 共享的 RBAC2 接口与 DDD 约束用例之间的边界。 */
@Service
@Profile("ddd")
@Qualifier("baseConstraintUseCase")
@RequiredArgsConstructor
public class DddConstraintService implements ConstraintUseCase {
  private final ConstraintApplicationService constraints;

  @Override
  public PageResult<ConstraintResult.Summary> list(SessionUser actor, ListConstraintsQuery query) {
    Type type = query.type();
    Relation relation = query.relation();
    String status = query.status();
    int page = query.page();
    int pageSize = query.pageSize();
    return call(() -> {
      DomainPage<Details> found = constraints.list(operator(actor),
          type == null ? null : AuthorizationRule.Type.valueOf(type.name()),
          relation == null ? null : AuthorizationRule.Relation.valueOf(relation.name()),
          status == null ? null : ResourceStatus.valueOf(status), page, pageSize);
      return new PageResult<>(found.items().stream().map(this::summary).toList(),
          page, pageSize, found.total());
    });
  }

  @Override
  public ConstraintResult get(SessionUser actor, GetConstraintQuery query) {
    long id = query.id();
    int page = query.page();
    int pageSize = query.pageSize();
    return call(() -> view(constraints.get(operator(actor), id, page, pageSize), page, pageSize));
  }

  @Override
  public ConstraintResult save(SessionUser actor, Long id, SaveConstraintCommand input) {
    AuthorizationRule rule = new AuthorizationRule(id, input.name(), AuthorizationRule.Type.valueOf(input.type().name()),
        AuthorizationRule.Relation.valueOf(input.relation().name()), ResourceStatus.valueOf(input.status()),
        input.memberIds(), input.limit(), input.dependency());
    return call(() -> view(constraints.save(operator(actor), rule), 1, 20));
  }

  @Override
  public ConstraintResult changeStatus(SessionUser actor, long id, String status) {
    return call(() -> view(constraints.changeStatus(operator(actor), id, ResourceStatus.valueOf(status)), 1, 20));
  }

  @Override
  public void delete(SessionUser actor, long id) {
    run(() -> constraints.delete(operator(actor), id));
  }

  public static ConstraintResult.Violation violation(VisibleViolation visible) {
    AuthorizationRule rule = visible.violation().rule();
    Long dependent = rule.dependency() == null ? null : rule.dependency().dependentMemberId();
    return new ConstraintResult.Violation(rule.id(), rule.name(), Type.valueOf(rule.type().name()),
        Relation.valueOf(rule.relation().name()), dependent == null ? rule.memberIds() : null,
        visible.violation().present(), dependent, visible.violation().missing(), visible.violation().subjects().stream()
            .map(subject -> new ConstraintResult.Subject(subject.id(), subject.name())).toList(),
        visible.omittedSubjects(), rule.limit(), visible.violation().actual());
  }

  private ConstraintResult view(Details details, int page, int pageSize) {
    AuthorizationRule rule = details.rule();
    ConstraintResult.Usage usage = details.holders() == null ? null : new ConstraintResult.Usage(rule.limit(),
        Math.toIntExact(details.holders().total()), new PageResult<>(details.holders().items().stream()
            .map(subject -> new ConstraintResult.Subject(subject.id(), subject.name())).toList(),
            page, pageSize, details.holders().total()));
    return new ConstraintResult(rule.id(), rule.name(), Type.valueOf(rule.type().name()),
        Relation.valueOf(rule.relation().name()), rule.status().name(), members(details.members()), usage,
        member(details.dependentMember()), members(details.prerequisiteMembers()));
  }

  private ConstraintResult.Summary summary(Details details) {
    AuthorizationRule rule = details.rule();
    return new ConstraintResult.Summary(rule.id(), rule.name(), Type.valueOf(rule.type().name()),
        Relation.valueOf(rule.relation().name()), rule.status().name(),
        member(details.dependentMember()), members(details.prerequisiteMembers()));
  }

  private ConstraintResult.Member member(Member member) {
    return member == null ? null
        : new ConstraintResult.Member(member.id(), member.name(), member.applicationId(), member.applicationName());
  }

  private List<ConstraintResult.Member> members(List<Member> entries) {
    return entries == null ? null : entries.stream().map(this::member).toList();
  }
}
