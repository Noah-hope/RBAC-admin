package com.rbac.rbac1unified.service.ddd.data;

import com.rbac.rbac1unified.config.AuditCommitted;
import com.rbac.rbac1unified.config.DataProtection;
import org.springframework.context.ApplicationEventPublisher;
import com.rbac.rbac1unified.service.ddd.application.shared.OperationRecord;
import com.rbac.rbac1unified.service.ddd.application.shared.OperationRecorder;
import com.rbac.rbac1unified.service.ddd.application.shared.OperationTarget;
import com.rbac.rbac1unified.service.ddd.application.auth.Operator;
import com.rbac.rbac1unified.mapper.OperationLogMapper;
import com.rbac.rbac1unified.mapper.OperationLogTargetMapper;
import com.rbac.rbac1unified.entity.OperationLog;
import com.rbac.rbac1unified.entity.OperationLogTarget;
import java.util.ArrayList;
import java.util.List;
import lombok.RequiredArgsConstructor;
import org.springframework.context.annotation.Profile;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

/** 把操作记录写入 sys_operation_log 和 sys_operation_log_target。 */
@Component
@Profile("ddd")
@RequiredArgsConstructor
public class OperationRecorderAdapter implements OperationRecorder {
  private final OperationLogMapper logs;
  private final OperationLogTargetMapper targets;
  private final DataProtection protection;
  private final ApplicationEventPublisher events;

  /** 记录全局可见的成功操作，必须与业务数据在同一事务内提交。 */
  @Override
  @Transactional(propagation = Propagation.MANDATORY)
  public void recordGlobal(Operator actor, String action, String detail, OperationTarget target) {
    save(OperationRecord.success(actor, action, OperationRecord.GLOBAL, detail), List.of(target));
  }

  /** 记录按用户管理范围可见的成功操作，必须与业务数据在同一事务内提交。 */
  @Override
  @Transactional(propagation = Propagation.MANDATORY)
  public void recordUserScope(
      Operator actor, String action, String detail, List<OperationTarget> targetList) {
    save(OperationRecord.success(actor, action, OperationRecord.USER_SCOPE, detail), targetList);
  }

  /** 在独立事务中记录失败操作，业务事务回滚时失败记录仍然保留。 */
  @Override
  @Transactional(propagation = Propagation.REQUIRES_NEW)
  public void recordFailure(Operator actor, String method, String route, String reason) {
    save(
        OperationRecord.failure(actor, method + " " + route + "，" + reason),
        List.of(OperationTarget.api(route)));
  }

  /** 先保存操作记录取得 ID，再按顺序为每个对象编号（从 1 开始）并批量保存。 */
  private void save(OperationRecord record, List<OperationTarget> targetList) {
    OperationLog log = new OperationLog();
    log.setScope(record.getScope());
    log.setAction(record.getAction());
    log.setActorName(protection.auditName(record.getActorName()));
    log.setOccurredAt(record.getOccurredAt());
    log.setDetail(record.getDetail());
    log.setActorUserId(record.getActorUserId());
    log.setResult(record.getResult());
    OperationLog logPo = logs.save(log);
    List<OperationLogTarget> rows = new ArrayList<>();
    for (OperationTarget target : targetList) {
      OperationLogTarget row = new OperationLogTarget();
      row.setTargetName(OperationTarget.TYPE_USER.equals(target.getTargetType())
          ? protection.auditName(target.getTargetName()) : target.getTargetName());
      row.setTargetType(target.getTargetType());
      row.setTargetId(target.getTargetId());
      row.setDepartmentIdAtEvent(target.getDepartmentIdAtEvent());
      row.setOperationLogId(logPo.getId());
      row.setTargetNo(rows.size() + 1);
      rows.add(row);
    }
    targets.saveAll(rows);
    events.publishEvent(new AuditCommitted(logPo.getId()));
  }
}
