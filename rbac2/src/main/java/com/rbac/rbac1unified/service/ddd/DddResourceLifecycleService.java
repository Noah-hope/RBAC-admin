package com.rbac.rbac1unified.service.ddd;

import static com.rbac.rbac1unified.service.ddd.DddBoundary.call;
import static com.rbac.rbac1unified.service.ddd.DddBoundary.operator;
import static com.rbac.rbac1unified.service.ddd.DddBoundary.run;

import com.rbac.rbac1unified.service.ResourceLifecycleService;
import com.rbac.rbac1unified.service.SessionUser;
import com.rbac.rbac1unified.service.ddd.application.auth.AuthorizationDetailsQuery;
import com.rbac.rbac1unified.service.ddd.application.lifecycle.ResourceLifecycleApplicationService;
import com.rbac.rbac1unified.service.ddd.application.role.RoleApplicationService;
import com.rbac.rbac1unified.service.ddd.domain.shared.ResourceStatus;
import com.rbac.rbac1unified.vo.RoleDetailsVO;
import lombok.RequiredArgsConstructor;
import org.springframework.context.annotation.Profile;
import org.springframework.stereotype.Service;

/** 将资源生命周期请求交给对应的 DDD 用例。 */
@Service
@Profile("ddd")
@RequiredArgsConstructor
public class DddResourceLifecycleService implements ResourceLifecycleService {
  private final ResourceLifecycleApplicationService lifecycle;
  private final RoleApplicationService roles;
  private final AuthorizationDetailsQuery authorization;

  @Override
  public void deleteUser(SessionUser actor, long id) {
    run(() -> lifecycle.deleteUser(operator(actor), id));
  }

  @Override
  public void deleteApplication(SessionUser actor, long id) {
    run(() -> lifecycle.deleteApplication(operator(actor), id));
  }

  @Override
  public void deletePermission(SessionUser actor, long appId, long id) {
    run(() -> lifecycle.deletePermission(operator(actor), appId, id));
  }

  @Override
  public RoleDetailsVO changeRoleStatus(SessionUser actor, long id, String status) {
    return call(() -> {
      RoleDetailsVO role = DddResponses.roleDetails(roles.changeStatus(operator(actor), id, ResourceStatus.valueOf(status)));
      return role.withAuthorization(role.status(), DddResponses.authorizationApps(authorization.role(id)));
    });
  }
}
