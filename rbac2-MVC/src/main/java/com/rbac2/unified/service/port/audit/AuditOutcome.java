package com.rbac2.unified.service.port.audit;

/** 被记录的业务操作的结果，与日志本身是否写入成功无关。 */
public enum AuditOutcome {
  SUCCESS,
  FAILURE
}
