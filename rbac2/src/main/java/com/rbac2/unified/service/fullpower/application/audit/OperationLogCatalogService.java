package com.rbac2.unified.service.fullpower.application.audit;

import com.rbac2.unified.service.fullpower.domain.collaboration.OperationJournalDependencies;
import com.rbac2.unified.service.fullpower.domain.model.DepartmentTree;
import com.rbac2.unified.service.fullpower.domain.model.OperationJournal;
import com.rbac2.unified.service.fullpower.domain.repository.DepartmentRepository;
import com.rbac2.unified.service.port.audit.gateway.OperationLogReader;
import com.rbac2.unified.service.port.audit.gateway.OperationLogWriter;
import com.rbac2.unified.service.port.audit.query.ListOperationLogsQuery;
import com.rbac2.unified.service.port.audit.result.OperationLogResult;
import com.rbac2.unified.service.port.shared.result.PageResult;
import com.rbac2.unified.service.shared.SessionUser;
import java.util.Set;
import lombok.RequiredArgsConstructor;
import org.springframework.context.annotation.Profile;
import org.springframework.stereotype.Service;

/** 为当前操作人装配审计范围和共享审计读写能力。 */
@Service
@Profile("fullpower")
@RequiredArgsConstructor
public class OperationLogCatalogService {
  private final DepartmentRepository departments;
  private final OperationLogReader reader;
  private final OperationLogWriter writer;

  /** 组装当前操作人的审计视图。 */
  public OperationJournal journal(SessionUser actor) {
    return new OperationJournal(actor, new OperationJournalDependencies(new DepartmentTree(departments), writer));
  }

  /** 按领域对象确定的范围读取日志页。 */
  public PageResult<OperationLogResult> list(Set<Long> scope, ListOperationLogsQuery query) {
    return scope == null ? reader.searchAll(query.keyword(), query.page(), query.pageSize())
        : reader.searchInDepartments(scope, query.keyword(), query.page(), query.pageSize());
  }
}
