package com.rbac.rbac1unified.service.ddd;

import com.rbac.rbac1unified.dto.RoleDTO;
import com.rbac.rbac1unified.service.AuthenticationFailure;
import com.rbac.rbac1unified.service.ManagementFailure;
import com.rbac.rbac1unified.service.SessionUser;
import com.rbac.rbac1unified.service.ddd.application.auth.Operator;
import com.rbac.rbac1unified.service.ddd.application.role.RoleCommand;
import com.rbac.rbac1unified.service.ddd.domain.request.RequestStatus;
import com.rbac.rbac1unified.service.ddd.domain.shared.DomainException;
import com.rbac.rbac1unified.service.ddd.domain.user.ManagementRole;
import java.util.function.Supplier;

/** 在 Service 边界转换共用输入和领域失败，不改变公共 HTTP 错误契约。 */
final class DddBoundary {

  private DddBoundary() {}

  /** 把已认证的共用身份转换为 DDD 操作者。 */
  static Operator operator(SessionUser actor) {
    return new Operator(actor.id(), actor.username(), actor.name(), actor.departmentId(),
        ManagementRole.valueOf(actor.managementRole()));
  }

  /** 把 DDD 操作者转换为会话拦截器使用的共用身份。 */
  static SessionUser sessionUser(Operator actor) {
    return new SessionUser(actor.id(), actor.username(), actor.name(), actor.departmentId(),
        actor.managementRole().name());
  }

  /** 角色创建、修改和审批共用相同的配置命令。 */
  static RoleCommand roleCommand(RoleDTO input) {
    return new RoleCommand(input.getName(), input.getDescription(), input.getPermissionIds(),
        input.getInheritedRoleIds());
  }

  /** 仅在提供了状态查询条件时转换为领域枚举。 */
  static RequestStatus requestStatus(String status) {
    return status == null ? null : RequestStatus.valueOf(status);
  }

  /** 应用服务已结束事务后，把已知的领域或认证错误转换为共用异常。 */
  static <T> T call(Supplier<T> useCase) {
    try {
      return useCase.get();
    } catch (com.rbac.rbac1unified.service.ddd.application.constraint.RuleConflict failure) {
      throw new com.rbac.rbac1unified.service.ConstraintFailure(
          failure.getViolations().stream().map(DddConstraintService::violation).toList());
    } catch (DomainException failure) {
      throw new ManagementFailure(
          ManagementFailure.Reason.valueOf(failure.reason().name()), failure.getMessage());
    } catch (com.rbac.rbac1unified.service.ddd.application.auth.AuthenticationFailure failure) {
      throw new AuthenticationFailure(
          AuthenticationFailure.Reason.valueOf(failure.getReason().name()),
          failure.getRetryAfterSeconds());
    }
  }

  /** 执行没有返回值的用例并使用同一套失败转换。 */
  static void run(Runnable useCase) {
    call(() -> {
      useCase.run();
      return null;
    });
  }
}
