package com.rbac2.unified.service.fullpower.application.constraint;

import com.rbac2.unified.service.fullpower.domain.constraint.CooccurrenceAuthorizationGateway;
import com.rbac2.unified.service.fullpower.domain.constraint.CooccurrenceRule;
import com.rbac2.unified.service.fullpower.domain.constraint.CooccurrenceRule.State;
import com.rbac2.unified.service.fullpower.domain.constraint.CooccurrenceRuleRepository;
import java.util.Optional;
import lombok.RequiredArgsConstructor;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Service;

/** 装配 FullPower 共现对象，并在启用场景先锁定再加载。 */
@Service
@RequiredArgsConstructor
@ConditionalOnProperty(name = "rbac.constraint.fullpower.enabled", havingValue = "true")
public class ConstraintCatalogService {
  private final CooccurrenceRuleRepository repository;
  private final CooccurrenceAuthorizationGateway authorization;

  /** 创建尚未持久化的共现对象。 */
  public CooccurrenceRule assemble(State state) {
    return new CooccurrenceRule(state, repository, authorization);
  }

  /** 加载共现规则并装配其协作端口。 */
  public Optional<CooccurrenceRule> find(long id) {
    return repository.findById(id).map(this::assemble);
  }

  /** 在同一事务的写锁内加载待启用的规则。 */
  public Optional<CooccurrenceRule> findForActivation(long id) {
    repository.lockChanges();
    return find(id);
  }
}
