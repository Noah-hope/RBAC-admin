package com.rbac2.unified.service.port.audit.gateway;

import com.rbac2.unified.service.shared.SessionUser;
import java.util.List;

/** 审计写入端口，区分业务事务内的成功记录和独立记录的失败操作。 */
public interface OperationLogWriter {
  /** 全局可见的受影响对象。 */
  record Target(String type, Long id, String name) {}

  /** 在当前业务事务保存一条全局成功记录。 */
  void recordGlobal(SessionUser actor, String action, String detail, Target target);

  /** 事件发生时的用户及部门。 */
  record UserTarget(long id, String name, Long departmentId) {}

  /** 在当前业务事务保存按部门可见的成功操作。 */
  void recordUserScope(SessionUser actor, String action, String detail, List<UserTarget> users);

  /** 使用独立事务记录失败的管理操作。 */
  void recordFailure(SessionUser actor, String method, String path, String reason);
}
