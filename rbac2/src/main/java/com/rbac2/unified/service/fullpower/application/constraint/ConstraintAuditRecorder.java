package com.rbac2.unified.service.fullpower.application.constraint;

import com.rbac2.unified.service.shared.SessionUser;

/** 在业务事务中记录 FullPower 共现规则的管理操作。 */
public interface ConstraintAuditRecorder {
  /** 保存全局可见的约束操作和目标快照。 */
  void record(SessionUser actor, String action, String detail, long ruleId, String ruleName);
}
