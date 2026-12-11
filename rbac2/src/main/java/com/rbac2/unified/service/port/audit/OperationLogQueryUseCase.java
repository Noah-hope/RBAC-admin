package com.rbac2.unified.service.port.audit;

import com.rbac2.unified.service.port.audit.query.ListOperationLogsQuery;
import com.rbac2.unified.service.port.audit.result.OperationLogResult;
import com.rbac2.unified.service.port.shared.result.PageResult;
import com.rbac2.unified.service.shared.SessionUser;

/** OperationLogQueryUseCase 的共用用例契约，由结构化和 DDD 实现分别提供。 */
public interface OperationLogQueryUseCase {
  /**
   * 分页查询操作记录。
   *
   * <p>部门管理员只能看到范围为 USER_SCOPE 且对象在事件发生时属于其管理部门的记录，
   * 并且每条记录只显示这些可见对象的名称。
   *
   * @param actor 当前操作人
   * @param query 查询条件和分页信息
   * @return 按发生时间倒序的一页记录
   */
  PageResult<OperationLogResult> list(SessionUser actor, ListOperationLogsQuery query);
}
