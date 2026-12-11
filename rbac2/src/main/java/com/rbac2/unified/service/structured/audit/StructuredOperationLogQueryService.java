package com.rbac2.unified.service.structured.audit;

import com.rbac2.unified.service.port.audit.OperationLogQueryUseCase;
import com.rbac2.unified.service.port.audit.query.ListOperationLogsQuery;
import com.rbac2.unified.service.port.audit.result.OperationLogResult;
import com.rbac2.unified.service.port.shared.result.PageResult;
import com.rbac2.unified.service.shared.SessionUser;
import com.rbac2.unified.service.structured.department.StructuredDepartmentService;
import com.rbac2.unified.service.port.audit.gateway.OperationLogReader;
import java.util.Set;
import java.util.stream.Collectors;
import lombok.RequiredArgsConstructor;
import org.springframework.context.annotation.Profile;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import static com.rbac2.unified.service.structured.department.StructuredDepartmentService.isTotalAdmin;

/**
 * 操作记录查询：总管理员看全部记录，部门管理员只看涉及其管理部门用户的记录。
 */
@Service
@Profile("structured")
@RequiredArgsConstructor
public class StructuredOperationLogQueryService implements OperationLogQueryUseCase {

  private final StructuredDepartmentService departments;

  private final OperationLogReader logs;

  /**
   * 分页查询操作记录。
   *
   * <p>部门管理员只能看到范围为 USER_SCOPE 且对象在事件发生时属于其管理部门的记录，
   * 并且每条记录只显示这些可见对象的名称。
   *
   * @param actor 当前操作人
   * @param query 操作记录筛选条件及分页信息
   * @return 按发生时间倒序的一页记录
   */
  @Transactional(readOnly = true)
  @Override
  public PageResult<OperationLogResult> list(SessionUser actor, ListOperationLogsQuery query) {
    if (isTotalAdmin(actor)) {
      return logs.searchAll(query.keyword(), query.page(), query.pageSize());
    }
    Set<Long> departmentIds = departments.managedDepartments(actor, null).stream()
        .map(department -> department.getId())
        .collect(Collectors.toSet());
    return logs.searchInDepartments(departmentIds, query.keyword(), query.page(), query.pageSize());
  }
}
