package com.rbac2.unified.service.fullpower.application.audit;

import com.rbac2.unified.service.fullpower.application.department.DepartmentCatalogService;
import com.rbac2.unified.service.port.audit.OperationLogQueryUseCase;
import com.rbac2.unified.service.port.audit.OperationLogUseCase;
import com.rbac2.unified.service.port.audit.gateway.OperationLogReader;
import com.rbac2.unified.service.port.audit.gateway.OperationLogWriter;
import com.rbac2.unified.service.port.audit.query.ListOperationLogsQuery;
import com.rbac2.unified.service.port.audit.result.OperationLogResult;
import com.rbac2.unified.service.port.shared.result.PageResult;
import com.rbac2.unified.service.shared.SessionUser;
import lombok.RequiredArgsConstructor;
import org.springframework.context.annotation.Primary;
import org.springframework.context.annotation.Profile;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** 审计读取使用共用分页读模型，按部门目录确定管理范围。 */
@Service
@Primary
@Profile("fullpower")
@RequiredArgsConstructor
public class FullPowerOperationLogService implements OperationLogQueryUseCase, OperationLogUseCase {
  private final DepartmentCatalogService departments;
  private final OperationLogReader reader;
  private final OperationLogWriter writer;

  /** 总管理员读全局记录，部门管理员只读范围内的用户记录。 */
  @Override
  @Transactional(readOnly = true)
  public PageResult<OperationLogResult> list(SessionUser actor, ListOperationLogsQuery query) {
    if ("TOTAL_ADMIN".equals(actor.managementRole())) {
      return reader.searchAll(query.keyword(), query.page(), query.pageSize());
    }
    return reader.searchInDepartments(departments.directory().managedDepartmentIds(actor), query.keyword(),
        query.page(), query.pageSize());
  }

  /** 保存业务失败审计。 */
  @Override
  public void recordFailure(SessionUser actor, String method, String path, String reason) {
    writer.recordFailure(actor, method, path, reason);
  }
}
