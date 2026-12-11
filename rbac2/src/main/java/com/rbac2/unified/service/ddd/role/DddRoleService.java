package com.rbac2.unified.service.ddd.role;

import com.rbac2.unified.service.ddd.application.auth.AuthorizationDetailsQuery;
import com.rbac2.unified.service.ddd.application.role.RoleApplicationService;
import com.rbac2.unified.service.ddd.domain.role.RoleType;
import com.rbac2.unified.service.ddd.shared.DddResponses;
import com.rbac2.unified.service.port.role.RoleUseCase;
import com.rbac2.unified.service.port.role.command.ConfigureRoleCommand;
import com.rbac2.unified.service.port.role.query.ListRolesQuery;
import com.rbac2.unified.service.port.role.result.RoleDetailsResult;
import com.rbac2.unified.service.port.role.result.RoleSummaryResult;
import com.rbac2.unified.service.port.shared.result.PageResult;
import com.rbac2.unified.service.shared.SessionUser;
import lombok.RequiredArgsConstructor;
import org.springframework.context.annotation.Profile;
import org.springframework.stereotype.Service;
import static com.rbac2.unified.service.ddd.shared.DddBoundary.call;
import static com.rbac2.unified.service.ddd.shared.DddBoundary.operator;
import static com.rbac2.unified.service.ddd.shared.DddBoundary.roleCommand;
import static com.rbac2.unified.service.ddd.shared.DddBoundary.run;
import static com.rbac2.unified.service.ddd.shared.DddResponses.page;
import static com.rbac2.unified.service.ddd.shared.DddResponses.roleDetails;

/** 接入 DDD 业务用例，保持 RoleUseCase 的共用接口契约。 */
@Service
@Profile("ddd")
@RequiredArgsConstructor
public class DddRoleService implements RoleUseCase {

  private final RoleApplicationService roles;
  private final AuthorizationDetailsQuery authorization;

  /** {@inheritDoc} */
  @Override
  public PageResult<RoleSummaryResult> list(SessionUser actor, ListRolesQuery query) {
    int page = query.page();
    int pageSize = query.pageSize();
    String keyword = query.keyword();
    String roleType = query.roleType();
    return call(() -> page(roles.list(operator(actor), page, pageSize, keyword, roleType == null ? null : RoleType.valueOf(roleType)), DddResponses::roleSummary));
  }

  /** {@inheritDoc} */
  @Override
  public RoleDetailsResult get(SessionUser actor, long roleId) {
    return call(() -> {
      RoleDetailsResult role = roleDetails(roles.get(operator(actor), roleId));
      return role.withAuthorization(role.status(), DddResponses.authorizationApps(authorization.role(role.id())));
    });
  }

  /** {@inheritDoc} */
  @Override
  public RoleDetailsResult create(SessionUser actor, ConfigureRoleCommand input) {
    return call(() -> roleDetails(roles.create(operator(actor), roleCommand(input))));
  }

  /** {@inheritDoc} */
  @Override
  public RoleDetailsResult update(SessionUser actor, long roleId, ConfigureRoleCommand input) {
    return call(() -> roleDetails(roles.update(operator(actor), roleId, roleCommand(input))));
  }

  /** {@inheritDoc} */
  @Override
  public void delete(SessionUser actor, long roleId) {
    run(() -> roles.delete(operator(actor), roleId));
  }
}
