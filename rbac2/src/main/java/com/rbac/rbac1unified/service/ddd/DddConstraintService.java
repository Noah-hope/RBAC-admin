package com.rbac.rbac1unified.service.ddd;

import static com.rbac.rbac1unified.service.ddd.DddBoundary.call;
import static com.rbac.rbac1unified.service.ddd.DddBoundary.operator;
import static com.rbac.rbac1unified.service.ddd.DddBoundary.run;

import com.rbac.rbac1unified.dto.ConstraintDTO;
import com.rbac.rbac1unified.entity.ConstraintRule.Relation;
import com.rbac.rbac1unified.entity.ConstraintRule.Type;
import com.rbac.rbac1unified.service.ConstraintService;
import com.rbac.rbac1unified.service.SessionUser;
import com.rbac.rbac1unified.service.ddd.application.constraint.ConstraintApplicationService;
import com.rbac.rbac1unified.service.ddd.application.constraint.ConstraintApplicationService.Details;
import com.rbac.rbac1unified.service.ddd.application.constraint.RuleConflict.VisibleViolation;
import com.rbac.rbac1unified.service.ddd.domain.constraint.AuthorizationRule;
import com.rbac.rbac1unified.service.ddd.domain.shared.DomainPage;
import com.rbac.rbac1unified.service.ddd.domain.shared.ResourceStatus;
import com.rbac.rbac1unified.vo.ConstraintVO;
import com.rbac.rbac1unified.vo.PageVO;
import lombok.RequiredArgsConstructor;
import org.springframework.context.annotation.Profile;
import org.springframework.stereotype.Service;

/** 共享的 RBAC2 接口与 DDD 约束用例之间的边界。 */
@Service
@Profile("ddd")
@RequiredArgsConstructor
public class DddConstraintService implements ConstraintService {
  private final ConstraintApplicationService constraints;

  @Override
  public PageVO<ConstraintVO.Summary> list(SessionUser actor, Type type, Relation relation, String status,
      int page, int pageSize) {
    return call(() -> {
      DomainPage<AuthorizationRule> found = constraints.list(operator(actor),
          type == null ? null : AuthorizationRule.Type.valueOf(type.name()),
          relation == null ? null : AuthorizationRule.Relation.valueOf(relation.name()),
          status == null ? null : ResourceStatus.valueOf(status), page, pageSize);
      return new PageVO<>(found.items().stream().map(rule -> new ConstraintVO.Summary(rule.id(), rule.name(),
          Type.valueOf(rule.type().name()), Relation.valueOf(rule.relation().name()), rule.status().name())).toList(),
          page, pageSize, found.total());
    });
  }

  @Override
  public ConstraintVO get(SessionUser actor, long id, int page, int pageSize) {
    return call(() -> view(constraints.get(operator(actor), id, page, pageSize), page, pageSize));
  }

  @Override
  public ConstraintVO save(SessionUser actor, Long id, ConstraintDTO input) {
    AuthorizationRule rule = new AuthorizationRule(id, input.name(), AuthorizationRule.Type.valueOf(input.type().name()),
        AuthorizationRule.Relation.valueOf(input.relation().name()), ResourceStatus.valueOf(input.status()),
        input.memberIds(), input.limit());
    return call(() -> view(constraints.save(operator(actor), rule), 1, 20));
  }

  @Override
  public ConstraintVO changeStatus(SessionUser actor, long id, String status) {
    return call(() -> view(constraints.changeStatus(operator(actor), id, ResourceStatus.valueOf(status)), 1, 20));
  }

  @Override
  public void delete(SessionUser actor, long id) {
    run(() -> constraints.delete(operator(actor), id));
  }

  static ConstraintVO.Violation violation(VisibleViolation visible) {
    AuthorizationRule rule = visible.violation().rule();
    return new ConstraintVO.Violation(rule.id(), rule.name(), Type.valueOf(rule.type().name()),
        Relation.valueOf(rule.relation().name()), rule.memberIds(), visible.violation().present(),
        visible.violation().missing(), visible.violation().subjects().stream()
            .map(subject -> new ConstraintVO.Subject(subject.id(), subject.name())).toList(),
        visible.omittedSubjects(), rule.limit(), visible.violation().actual());
  }

  private ConstraintVO view(Details details, int page, int pageSize) {
    AuthorizationRule rule = details.rule();
    ConstraintVO.Usage usage = details.holders() == null ? null : new ConstraintVO.Usage(rule.limit(),
        Math.toIntExact(details.holders().total()), new PageVO<>(details.holders().items().stream()
            .map(subject -> new ConstraintVO.Subject(subject.id(), subject.name())).toList(),
            page, pageSize, details.holders().total()));
    return new ConstraintVO(rule.id(), rule.name(), Type.valueOf(rule.type().name()),
        Relation.valueOf(rule.relation().name()), rule.status().name(), details.members().stream()
            .map(member -> new ConstraintVO.Member(member.id(), member.name(), member.applicationId(),
                member.applicationName())).toList(), usage);
  }
}
