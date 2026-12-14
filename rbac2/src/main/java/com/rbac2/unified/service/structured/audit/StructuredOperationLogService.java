package com.rbac2.unified.service.structured.audit;

import com.rbac2.unified.infrastructure.persistence.entity.OperationLogTarget;
import com.rbac2.unified.infrastructure.persistence.entity.UserAccount;
import com.rbac2.unified.service.port.audit.OperationLogQueryUseCase;
import com.rbac2.unified.service.port.audit.OperationLogUseCase;
import com.rbac2.unified.service.port.audit.gateway.OperationLogReader;
import com.rbac2.unified.service.port.audit.gateway.OperationLogWriter.Target;
import com.rbac2.unified.service.port.audit.gateway.OperationLogWriter.UserTarget;
import com.rbac2.unified.service.port.audit.gateway.OperationLogWriter;
import com.rbac2.unified.service.port.audit.query.ListOperationLogsQuery;
import com.rbac2.unified.service.port.audit.result.OperationLogResult;
import com.rbac2.unified.service.port.auth.gateway.ProfileProtection;
import com.rbac2.unified.service.port.shared.result.PageResult;
import com.rbac2.unified.service.shared.SessionUser;
import com.rbac2.unified.service.structured.department.StructuredDepartmentService;
import java.util.List;
import java.util.Set;
import java.util.stream.Collectors;
import lombok.RequiredArgsConstructor;
import org.springframework.context.annotation.Profile;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

/**
 * 按管理范围查询操作记录，并记录业务变更和失败操作。
 *
 * <p>成功记录必须在业务事务内写入（MANDATORY），与业务数据一起提交或回滚；失败记录使用独立事务，
 * 业务事务回滚后仍能保留。对象快照记下事件发生时的名称和所属部门，后续改名或调部门不影响历史记录的可见范围。
 */
@Service
@Profile("structured")
@RequiredArgsConstructor
public class StructuredOperationLogService implements OperationLogQueryUseCase, OperationLogUseCase {

  private final ProfileProtection<UserAccount> protection;

  private final OperationLogWriter writer;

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
    if (actor.totalAdmin()) {
      return logs.searchAll(query.keyword(), query.page(), query.pageSize());
    }
    Set<Long> departmentIds = departments.managedDepartments(actor, null).stream()
        .map(department -> department.getId())
        .collect(Collectors.toSet());
    return logs.searchInDepartments(departmentIds, query.keyword(), query.page(), query.pageSize());
  }

  /**
   * 记录只有总管理员可见的全局变更，例如应用、权限、角色和 API 的修改。
   *
   * @param actor 操作人
   * @param action 动作名称
   * @param detail 变更详情
   * @param targetType 对象类型，见 {@link OperationLogTarget} 中的常量
   * @param targetId 对象 ID
   * @param targetName 对象名称
   */
  @Transactional(propagation = Propagation.MANDATORY)
  public void recordGlobalChange(
      SessionUser actor,
      String action,
      String detail,
      String targetType,
      long targetId,
      String targetName) {
    writer.recordGlobal(actor, action, detail, new Target(targetType, targetId, targetName));
  }

  /**
   * 记录针对单个用户的变更，部门管理员可按事件发生时的部门看到。
   *
   * @param actor 操作人
   * @param action 动作名称
   * @param detail 变更详情
   * @param user 被操作的用户
   * @param departmentIdAtEvent 事件发生时用户所属部门；调部门时由调用方决定记旧部门还是新部门
   */
  @Transactional(propagation = Propagation.MANDATORY)
  public void recordUserChange(
      SessionUser actor, String action, String detail, UserAccount user, long departmentIdAtEvent) {
    writer.recordUserScope(actor, action, detail,
        List.of(new UserTarget(user.getId(), protection.name(user), departmentIdAtEvent)));
  }

  /**
   * 记录一次影响多个用户的变更（如批量调整角色），每个用户一个对象快照，按传入顺序编号。
   *
   * @param actor 操作人
   * @param action 动作名称
   * @param detail 变更详情
   * @param users 被操作的用户，快照取各自当前所属部门
   */
  @Transactional(propagation = Propagation.MANDATORY)
  public void recordUserChanges(
      SessionUser actor, String action, String detail, List<UserAccount> users) {
    writer.recordUserScope(actor, action, detail, users.stream()
        .map(user -> new UserTarget(user.getId(), protection.name(user), user.getDepartmentId())).toList());
  }

  /**
   * 在独立事务中记录失败的管理操作，业务事务回滚后仍然保留。
   *
   * @param actor 操作人
   * @param method HTTP 方法
   * @param path 请求路径，同时作为对象名称
   * @param reason 失败原因
   */
  @Override
  public void recordFailure(SessionUser actor, String method, String path, String reason) {
    writer.recordFailure(actor, method, path, reason);
  }
}
