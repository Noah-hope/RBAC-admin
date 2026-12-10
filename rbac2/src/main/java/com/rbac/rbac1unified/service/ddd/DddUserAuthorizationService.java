package com.rbac.rbac1unified.service.ddd;

import static com.rbac.rbac1unified.service.ddd.DddBoundary.call;
import static com.rbac.rbac1unified.service.ddd.DddBoundary.operator;
import static com.rbac.rbac1unified.service.ddd.DddResponses.batchRole;
import static com.rbac.rbac1unified.service.ddd.DddResponses.userRole;

import com.rbac.rbac1unified.dto.BatchRoleChangeDTO;
import com.rbac.rbac1unified.service.SessionUser;
import com.rbac.rbac1unified.service.UserAuthorizationService;
import com.rbac.rbac1unified.service.ddd.application.user.BatchAction;
import com.rbac.rbac1unified.service.ddd.application.user.UserRoleApplicationService;
import com.rbac.rbac1unified.vo.BatchRoleVO;
import com.rbac.rbac1unified.vo.UserRoleVO;
import java.util.List;
import lombok.RequiredArgsConstructor;
import org.springframework.context.annotation.Profile;
import org.springframework.stereotype.Service;

/** 接入 DDD 业务用例，保持 UserAuthorizationService 的共用接口契约。 */
@Service
@Profile("ddd")
@RequiredArgsConstructor
public class DddUserAuthorizationService implements UserAuthorizationService {

  private final UserRoleApplicationService users;

  /** {@inheritDoc} */
  @Override
  public UserRoleVO replace(SessionUser actor, long userId, List<Long> roleIds) {
    return call(() -> userRole(users.replace(operator(actor), userId, roleIds)));
  }

  /** {@inheritDoc} */
  @Override
  public BatchRoleVO batch(SessionUser actor, BatchRoleChangeDTO request) {
    return call(() -> batchRole(users.batch(operator(actor), BatchAction.valueOf(request.action()), request.userIds(), request.roleIds())));
  }
}
