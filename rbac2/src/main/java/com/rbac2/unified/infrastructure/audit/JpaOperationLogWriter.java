package com.rbac2.unified.infrastructure.audit;

import com.rbac2.unified.infrastructure.persistence.entity.OperationLog;
import com.rbac2.unified.infrastructure.persistence.entity.OperationLogTarget;
import com.rbac2.unified.infrastructure.persistence.mapper.OperationLogMapper;
import com.rbac2.unified.infrastructure.persistence.mapper.OperationLogTargetMapper;
import com.rbac2.unified.infrastructure.security.DataProtection;
import com.rbac2.unified.service.port.audit.gateway.OperationLogWriter;
import com.rbac2.unified.service.shared.SessionUser;
import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.List;
import lombok.RequiredArgsConstructor;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

/** 在现有审计表写入事件，并通过提交事件向审计存储投递。 */
@Component
@RequiredArgsConstructor
public class JpaOperationLogWriter implements OperationLogWriter {
  private final OperationLogMapper logs;
  private final OperationLogTargetMapper targets;
  private final DataProtection protection;
  private final ApplicationEventPublisher events;

  /** 将成功日志和业务变更一起提交。 */
  @Override
  @Transactional(propagation = Propagation.MANDATORY)
  public void recordGlobal(SessionUser actor, String action, String detail, Target target) {
    long id = saveLog(actor, action, detail, OperationLog.SUCCESS, OperationLog.GLOBAL);
    Target snapshot = OperationLogTarget.USER.equals(target.type())
        ? new Target(target.type(), target.id(), protection.auditName(target.name())) : target;
    targets.save(target(id, 1, snapshot, null));
    events.publishEvent(new AuditCommitted(id));
  }

  /** 保留每个受影响用户的加密姓名及当时所属部门。 */
  @Override
  @Transactional(propagation = Propagation.MANDATORY)
  public void recordUserScope(SessionUser actor, String action, String detail, List<UserTarget> users) {
    long id = saveLog(actor, action, detail, OperationLog.SUCCESS, OperationLog.USER_SCOPE);
    List<OperationLogTarget> rows = new ArrayList<>();
    for (UserTarget user : users) {
      rows.add(target(id, rows.size() + 1,
          new Target(OperationLogTarget.USER, user.id(), protection.auditName(user.name())), user.departmentId()));
    }
    targets.saveAll(rows);
    events.publishEvent(new AuditCommitted(id));
  }

  /** 在业务事务外记录失败原因。 */
  @Override
  @Transactional(propagation = Propagation.REQUIRES_NEW)
  public void recordFailure(SessionUser actor, String method, String path, String reason) {
    long id = saveLog(actor, "操作失败", method + " " + path + "，" + reason, OperationLog.FAILURE, OperationLog.GLOBAL);
    targets.save(target(id, 1, new Target(OperationLogTarget.API, null, path), null));
    events.publishEvent(new AuditCommitted(id));
  }

  /** 执行审计字段映射并保存目标。 */
  private long saveLog(SessionUser actor, String action, String detail, String result, String scope) {
    OperationLog log = new OperationLog();
    log.setOccurredAt(LocalDateTime.now(ZoneOffset.UTC));
    log.setActorUserId(actor.id());
    log.setActorName(protection.auditName(actor.name()));
    log.setScope(scope);
    log.setAction(action);
    log.setDetail(detail);
    log.setResult(result);
    return logs.save(log).getId();
  }

  private OperationLogTarget target(long logId, int targetNo, Target item, Long departmentId) {

    OperationLogTarget target = new OperationLogTarget();
    target.setOperationLogId(logId);
    target.setTargetNo(targetNo);
    target.setDepartmentIdAtEvent(departmentId);
    target.setTargetType(item.type());
    target.setTargetId(item.id());
    target.setTargetName(item.name());
    return target;
  }
}
