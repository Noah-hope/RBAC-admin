package com.rbac2.unified.service.ddd.domain.model;

import com.rbac2.unified.service.shared.SessionUser;
import java.util.Set;

/** 操作日志的可见范围只由当前管理身份及组织树决定。 */
public record OperationJournal(SessionUser actor) {

  /** 全局日志只向总管理员开放。 */
  public boolean global() {
    return actor.totalAdmin();
  }

  /** 部门管理员只能检索本部门和全部下级部门的历史记录。 */
  public Set<Long> visibleDepartments(DepartmentTree tree) {
    return tree.scopeOf(actor);
  }
}
