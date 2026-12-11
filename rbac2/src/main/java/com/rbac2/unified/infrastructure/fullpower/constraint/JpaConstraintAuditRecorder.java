package com.rbac2.unified.infrastructure.fullpower.constraint;

import com.rbac2.unified.infrastructure.audit.AuditCommitted;
import com.rbac2.unified.infrastructure.persistence.entity.OperationLog;
import com.rbac2.unified.infrastructure.persistence.entity.OperationLogTarget;
import com.rbac2.unified.infrastructure.persistence.mapper.OperationLogMapper;
import com.rbac2.unified.infrastructure.persistence.mapper.OperationLogTargetMapper;
import com.rbac2.unified.infrastructure.security.DataProtection;
import com.rbac2.unified.service.fullpower.application.constraint.ConstraintAuditRecorder;
import com.rbac2.unified.service.shared.SessionUser;
import java.time.LocalDateTime;
import java.time.ZoneOffset;
import lombok.RequiredArgsConstructor;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

/** 将 FullPower 约束管理操作送入现有共享审计存储。 */
@Component
@RequiredArgsConstructor
public class JpaConstraintAuditRecorder implements ConstraintAuditRecorder {
  private static final String CONSTRAINT = "CONSTRAINT";

  private final OperationLogMapper logs;
  private final OperationLogTargetMapper targets;
  private final DataProtection protection;
  private final ApplicationEventPublisher events;

  /** 将成功日志与约束变更一起提交，并复用已有异步投递事件。 */
  @Override
  @Transactional(propagation = Propagation.MANDATORY)
  public void record(SessionUser actor, String action, String detail, long ruleId, String ruleName) {
    OperationLog log = new OperationLog();
    log.setOccurredAt(LocalDateTime.now(ZoneOffset.UTC));
    log.setActorUserId(actor.id());
    log.setActorName(protection.auditName(actor.name()));
    log.setScope(OperationLog.GLOBAL);
    log.setAction(action);
    log.setDetail(detail);
    log.setResult(OperationLog.SUCCESS);
    long logId = logs.save(log).getId();

    OperationLogTarget target = new OperationLogTarget();
    target.setOperationLogId(logId);
    target.setTargetNo(1);
    target.setTargetType(CONSTRAINT);
    target.setTargetId(ruleId);
    target.setTargetName(ruleName);
    targets.save(target);
    events.publishEvent(new AuditCommitted(logId));
  }
}
