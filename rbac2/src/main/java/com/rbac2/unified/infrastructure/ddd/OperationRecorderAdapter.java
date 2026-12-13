package com.rbac2.unified.infrastructure.ddd;

import com.rbac2.unified.service.ddd.application.auth.Operator;
import com.rbac2.unified.service.ddd.application.shared.OperationRecorder;
import com.rbac2.unified.service.ddd.application.shared.OperationTarget;
import com.rbac2.unified.service.ddd.shared.DddBoundary;
import com.rbac2.unified.service.port.audit.gateway.OperationLogWriter.Target;
import com.rbac2.unified.service.port.audit.gateway.OperationLogWriter.UserTarget;
import com.rbac2.unified.service.port.audit.gateway.OperationLogWriter;
import java.util.List;
import lombok.RequiredArgsConstructor;
import org.springframework.context.annotation.Profile;
import org.springframework.stereotype.Component;

/** 将 DDD 操作者与目标快照映射到共享审计写入端口。 */
@Component
@Profile("ddd")
@RequiredArgsConstructor
public class OperationRecorderAdapter implements OperationRecorder {
  private final OperationLogWriter writer;

  /** 记录全局可见的成功操作，必须与业务数据在同一事务内提交。 */
  @Override
  public void recordGlobal(Operator actor, String action, String detail, OperationTarget target) {
    writer.recordGlobal(DddBoundary.sessionUser(actor), action, detail,
        new Target(target.getTargetType(), target.getTargetId(), target.getTargetName()));
  }

  /** 记录按用户管理范围可见的成功操作，必须与业务数据在同一事务内提交。 */
  @Override
  public void recordUserScope(
      Operator actor, String action, String detail, List<OperationTarget> targetList) {
    writer.recordUserScope(DddBoundary.sessionUser(actor), action, detail, targetList.stream()
        .map(item -> new UserTarget(item.getTargetId(), item.getTargetName(), item.getDepartmentIdAtEvent())).toList());
  }

  /** 在独立事务中记录失败操作，业务事务回滚时失败记录仍然保留。 */
  @Override
  public void recordFailure(Operator actor, String method, String route, String reason) {
    writer.recordFailure(DddBoundary.sessionUser(actor), method, route, reason);
  }
}
