package com.rbac2.unified.service.ddd.lifecycle;

import com.rbac2.unified.service.ddd.application.auth.AuthorizationDetailsQuery;
import com.rbac2.unified.service.ddd.application.lifecycle.ResourceLifecycleApplicationService;
import com.rbac2.unified.service.ddd.application.role.RoleApplicationService;
import com.rbac2.unified.service.ddd.domain.shared.ResourceStatus;
import com.rbac2.unified.service.ddd.shared.DddResponses;
import com.rbac2.unified.service.port.lifecycle.ResourceLifecycleUseCase;
import com.rbac2.unified.service.port.role.result.RoleDetailsResult;
import com.rbac2.unified.service.shared.SessionUser;
import lombok.RequiredArgsConstructor;
import org.springframework.context.annotation.Profile;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import static com.rbac2.unified.service.ddd.shared.DddBoundary.call;
import static com.rbac2.unified.service.ddd.shared.DddBoundary.operator;
import static com.rbac2.unified.service.ddd.shared.DddBoundary.run;

/** 将资源生命周期请求交给对应的 DDD 用例。 */
@Service
@Profile("ddd")
@RequiredArgsConstructor
public class DddResourceLifecycleService implements ResourceLifecycleUseCase {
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
  @Transactional
  public RoleDetailsResult changeRoleStatus(SessionUser actor, long id, String status) {
    return call(() -> {
      RoleDetailsResult role = DddResponses.roleDetails(roles.changeStatus(operator(actor), id, ResourceStatus.valueOf(status)));
      return role.withAuthorization(role.status(), authorization.role(id));
    });
  }
}
