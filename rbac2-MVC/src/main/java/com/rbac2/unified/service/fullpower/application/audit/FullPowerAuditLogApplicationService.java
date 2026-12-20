package com.rbac2.unified.service.fullpower.application.audit;

import com.rbac2.unified.service.port.audit.AuditLogUseCase;
import com.rbac2.unified.service.port.audit.command.WriteAuditLogCommand;
import com.rbac2.unified.service.port.audit.query.ListAuditLogsQuery;
import com.rbac2.unified.service.port.audit.result.AuditLogResult;
import com.rbac2.unified.service.port.common.PageResult;
import lombok.RequiredArgsConstructor;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** 接入应用的操作日志用例。只读事务用于查询 MySQL 身份资料，日志由 MongoDB 保存。 */
@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
@ConditionalOnProperty(name = "app.backend-strategy", havingValue = "fullpower")
public class FullPowerAuditLogApplicationService implements AuditLogUseCase {

  private final AuditLogCatalogService catalog;

  /** 记录当前应用的业务操作，重复提交时返回首次写入的日志。 */
  @Override
  public AuditLogResult writeAuditLog(WriteAuditLogCommand command) {
    return catalog.writeAuditLog(command);
  }

  /** 组合筛选并分页返回当前应用的操作日志。 */
  @Override
  public PageResult<AuditLogResult> listAuditLogs(ListAuditLogsQuery query) {
    return catalog.listAuditLogs(query);
  }
}
