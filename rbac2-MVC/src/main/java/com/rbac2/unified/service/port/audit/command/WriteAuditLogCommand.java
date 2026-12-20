package com.rbac2.unified.service.port.audit.command;

import com.rbac2.unified.service.port.audit.AuditOutcome;
import java.util.Map;
import java.util.UUID;

/** 接入应用提交的操作内容。未指定操作结果时，API 层传入 SUCCESS。 */
public record WriteAuditLogCommand(
    UUID requestId,
    String type,
    String objectType,
    String objectId,
    String target,
    Map<String, Object> before,
    Map<String, Object> after,
    AuditOutcome result,
    Map<String, Object> context) {
  /** 避免输出业务数据和操作对象。 */
  @Override
  public String toString() {
    return "WriteAuditLogCommand[已隐藏]";
  }
}
