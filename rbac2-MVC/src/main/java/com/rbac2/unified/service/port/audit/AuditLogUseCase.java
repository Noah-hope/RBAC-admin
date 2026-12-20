package com.rbac2.unified.service.port.audit;

import com.rbac2.unified.service.port.audit.command.WriteAuditLogCommand;
import com.rbac2.unified.service.port.audit.query.ListAuditLogsQuery;
import com.rbac2.unified.service.port.audit.result.AuditLogResult;
import com.rbac2.unified.service.port.common.PageResult;

/** 接入应用通过当前会话写入和查询本应用的操作日志。 */
public interface AuditLogUseCase {

  /** 从会话确定应用和操作人。同一应用重复提交相同 requestId 时返回原记录。 */
  AuditLogResult writeAuditLog(WriteAuditLogCommand command);

  /** 仅查询当前应用的外部日志，按操作时间和日志编号倒序分页。 */
  PageResult<AuditLogResult> listAuditLogs(ListAuditLogsQuery query);
}
