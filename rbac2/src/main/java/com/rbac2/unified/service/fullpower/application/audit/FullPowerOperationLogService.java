package com.rbac2.unified.service.fullpower.application.audit;

import com.rbac2.unified.service.port.audit.OperationLogQueryUseCase;
import com.rbac2.unified.service.port.audit.OperationLogUseCase;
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
  private final OperationLogCatalogService catalog;

  /** 总管理员读全局记录，部门管理员只读范围内的用户记录。 */
  @Override
  @Transactional(readOnly = true)
  public PageResult<OperationLogResult> list(SessionUser actor, ListOperationLogsQuery query) {
    return catalog.list(catalog.journal(actor).visibleDepartments(), query);
  }

  /** 保存业务失败审计。 */
  @Override
  public void recordFailure(SessionUser actor, String method, String path, String reason) {
    catalog.journal(actor).recordFailure(method, path, reason);
  }
}
