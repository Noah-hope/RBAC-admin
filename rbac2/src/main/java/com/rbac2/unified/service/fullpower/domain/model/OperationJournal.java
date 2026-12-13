package com.rbac2.unified.service.fullpower.domain.model;

import com.rbac2.unified.service.fullpower.domain.collaboration.OperationJournalDependencies;
import com.rbac2.unified.service.shared.SessionUser;
import java.util.Set;
import lombok.RequiredArgsConstructor;

/** 按操作人决定日志可见范围，查询结果由共享审计设施投影。 */
@RequiredArgsConstructor
public final class OperationJournal {
  private final SessionUser actor;
  private final OperationJournalDependencies dependencies;

  /** 总管理员读取全局日志，部门管理员仅可读取管理范围内的日志。 */
  public Set<Long> visibleDepartments() {
    return actor.totalAdmin() ? null : dependencies.departments().managedDepartmentIds(actor);
  }

  /** 保存当前操作人的失败记录。 */
  public void recordFailure(String method, String path, String reason) {
    dependencies.writer().recordFailure(actor, method, path, reason);
  }
}
