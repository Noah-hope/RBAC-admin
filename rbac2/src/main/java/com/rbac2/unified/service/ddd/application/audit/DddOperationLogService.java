package com.rbac2.unified.service.ddd.application.audit;

import com.rbac2.unified.service.ddd.domain.model.OperationJournal;
import com.rbac2.unified.service.ddd.domain.repository.DepartmentRepository;
import com.rbac2.unified.service.port.audit.OperationLogQueryUseCase;
import com.rbac2.unified.service.port.audit.OperationLogUseCase;
import com.rbac2.unified.service.port.audit.gateway.OperationLogReader;
import com.rbac2.unified.service.port.audit.gateway.OperationLogWriter;
import com.rbac2.unified.service.port.audit.query.ListOperationLogsQuery;
import com.rbac2.unified.service.port.audit.result.OperationLogResult;
import com.rbac2.unified.service.port.shared.result.PageResult;
import com.rbac2.unified.service.shared.SessionUser;
import lombok.RequiredArgsConstructor;
import org.springframework.context.annotation.Profile;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * 按管理范围查询操作记录，记录失败操作。
 *
 * <p>总管理员查看全部记录；部门管理员只查看本部门及下级部门用户的管理记录，
 * 以操作发生时用户所属的部门判断，全局记录不可见。管理范围由 {@link OperationJournal} 计算。
 */
@Service
@Profile("ddd")
@RequiredArgsConstructor
public class DddOperationLogService implements OperationLogQueryUseCase, OperationLogUseCase {

  private final OperationLogWriter recorder;
  private final DepartmentRepository departments;
  private final OperationLogReader logs;

  /** 分页搜索操作者可以查看的操作记录。 */
  @Override
  @Transactional(readOnly = true)
  public PageResult<OperationLogResult> list(SessionUser actor, ListOperationLogsQuery query) {
    String keyword = query.keyword();
    int page = query.page();
    int pageSize = query.pageSize();
    OperationJournal journal = new OperationJournal(actor);
    if (journal.global()) return logs.searchAll(keyword, page, pageSize);
    return logs.searchInDepartments(
        journal.visibleDepartments(departments.loadTree()), keyword, page, pageSize);
  }

  /** 向共享审计端口记录被拒绝的操作。 */
  @Override
  public void recordFailure(SessionUser actor, String method, String path, String reason) {
    recorder.recordFailure(actor, method, path, reason);
  }
}
