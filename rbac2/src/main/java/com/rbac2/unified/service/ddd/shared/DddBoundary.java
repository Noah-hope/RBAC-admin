package com.rbac2.unified.service.ddd.shared;

import com.rbac2.unified.service.ddd.application.auth.Operator;
import com.rbac2.unified.service.ddd.application.constraint.RuleConflict.VisibleViolation;
import com.rbac2.unified.service.ddd.application.role.RoleCommand;
import com.rbac2.unified.service.ddd.domain.constraint.AuthorizationRule;
import com.rbac2.unified.service.ddd.domain.request.RequestStatus;
import com.rbac2.unified.service.ddd.domain.shared.DomainException;
import com.rbac2.unified.service.ddd.domain.user.ManagementRole;
import com.rbac2.unified.service.port.constraint.ConstraintFailure;
import com.rbac2.unified.service.port.constraint.result.ConstraintResult;
import com.rbac2.unified.service.port.constraint.type.ConstraintType.Relation;
import com.rbac2.unified.service.port.constraint.type.ConstraintType.Type;
import com.rbac2.unified.service.port.role.command.ConfigureRoleCommand;
import com.rbac2.unified.service.shared.AuthenticationFailure;
import com.rbac2.unified.service.shared.ManagementFailure;
import com.rbac2.unified.service.shared.SessionUser;
import java.util.function.Supplier;

/** 在 Service 边界转换共用输入和领域失败，不改变公共 HTTP 错误契约。 */
public final class DddBoundary {

  private DddBoundary() {}

  /** 把已认证的共用身份转换为 DDD 操作者。 */
  public static Operator operator(SessionUser actor) {
    return new Operator(actor.id(), actor.username(), actor.name(), actor.departmentId(),
        ManagementRole.valueOf(actor.managementRole()));
  }

  /** 把 DDD 操作者转换为会话拦截器使用的共用身份。 */
  public static SessionUser sessionUser(Operator actor) {
    return new SessionUser(actor.id(), actor.username(), actor.name(), actor.departmentId(),
        actor.managementRole().name());
  }

  /** 角色创建、修改和审批共用相同的配置命令。 */
  public static RoleCommand roleCommand(ConfigureRoleCommand input) {
    return new RoleCommand(input.getName(), input.getDescription(), input.getPermissionIds(),
        input.getInheritedRoleIds());
  }

  /** 仅在提供了状态查询条件时转换为领域枚举。 */
  public static RequestStatus requestStatus(String status) {
    return status == null ? null : RequestStatus.valueOf(status);
  }

  /** 应用服务已结束事务后，把已知的领域或认证错误转换为共用异常。 */
  public static <T> T call(Supplier<T> useCase) {
    try {
      return useCase.get();
    } catch (com.rbac2.unified.service.ddd.application.constraint.RuleConflict failure) {
      throw new ConstraintFailure(
          failure.getViolations().stream().map(DddBoundary::violation).toList());
    } catch (DomainException failure) {
      throw managementFailure(failure);
    } catch (com.rbac2.unified.service.ddd.application.auth.AuthenticationFailure failure) {
      throw new AuthenticationFailure(
          AuthenticationFailure.Reason.valueOf(failure.getReason().name()),
          failure.getRetryAfterSeconds());
    }
  }

  /** 将按管理范围裁剪的领域冲突转成共享错误明细。 */
  private static ConstraintResult.Violation violation(VisibleViolation visible) {
    AuthorizationRule rule = visible.violation().rule();
    Long dependent = rule.dependency() == null ? null : rule.dependency().dependentMemberId();
    return new ConstraintResult.Violation(rule.id(), rule.name(), Type.valueOf(rule.type().name()),
        Relation.valueOf(rule.relation().name()), dependent == null ? rule.memberIds() : null,
        visible.violation().present(), dependent, visible.violation().missing(), visible.violation().subjects().stream()
            .map(subject -> new ConstraintResult.Subject(subject.id(), subject.name())).toList(),
        visible.omittedSubjects(), rule.limit(), visible.violation().actual());
  }

  /** 让同步和异步边界使用相同的业务错误映射。 */
  public static ManagementFailure managementFailure(DomainException failure) {
    return new ManagementFailure(ManagementFailure.Reason.valueOf(failure.reason().name()), failure.getMessage());
  }

  /** 执行没有返回值的用例并使用同一套失败转换。 */
  public static void run(Runnable useCase) {
    call(() -> {
      useCase.run();
      return null;
    });
  }
}
