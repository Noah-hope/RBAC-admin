package com.rbac2.unified.service.ddd.user;

import com.rbac2.unified.service.ddd.application.user.BatchAction;
import com.rbac2.unified.service.ddd.application.user.UserRoleApplicationService;
import com.rbac2.unified.service.port.user.UserAuthorizationUseCase;
import com.rbac2.unified.service.port.user.command.ChangeUserRolesCommand;
import com.rbac2.unified.service.port.user.result.BatchRoleResult;
import com.rbac2.unified.service.port.user.result.UserRoleResult;
import com.rbac2.unified.service.shared.SessionUser;
import java.util.List;
import lombok.RequiredArgsConstructor;
import org.springframework.context.annotation.Profile;
import org.springframework.stereotype.Service;
import static com.rbac2.unified.service.ddd.shared.DddBoundary.call;
import static com.rbac2.unified.service.ddd.shared.DddBoundary.operator;
import static com.rbac2.unified.service.ddd.shared.DddResponses.batchRole;
import static com.rbac2.unified.service.ddd.shared.DddResponses.userRole;

/** 接入 DDD 业务用例，保持 UserAuthorizationUseCase 的共用接口契约。 */
@Service
@Profile("ddd")
@RequiredArgsConstructor
public class DddUserAuthorizationService implements UserAuthorizationUseCase {

  private final UserRoleApplicationService users;

  /** {@inheritDoc} */
  @Override
  public UserRoleResult replace(SessionUser actor, long userId, List<Long> roleIds) {
    return call(() -> userRole(users.replace(operator(actor), userId, roleIds)));
  }

  /** {@inheritDoc} */
  @Override
  public BatchRoleResult batch(SessionUser actor, ChangeUserRolesCommand request) {
    return call(() -> batchRole(users.batch(operator(actor), BatchAction.valueOf(request.action()), request.userIds(), request.roleIds())));
  }
}
