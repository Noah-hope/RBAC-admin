package com.rbac.rbac1unified.service.ddd;

import static com.rbac.rbac1unified.service.ddd.DddBoundary.call;
import static com.rbac.rbac1unified.service.ddd.DddBoundary.operator;
import static com.rbac.rbac1unified.service.ddd.DddBoundary.roleCommand;
import static com.rbac.rbac1unified.service.ddd.DddBoundary.run;
import static com.rbac.rbac1unified.service.ddd.DddResponses.page;
import static com.rbac.rbac1unified.service.ddd.DddResponses.roleDetails;

import com.rbac.rbac1unified.dto.RoleDTO;
import com.rbac.rbac1unified.service.RoleService;
import com.rbac.rbac1unified.service.SessionUser;
import com.rbac.rbac1unified.service.ddd.application.auth.AuthorizationDetailsQuery;
import com.rbac.rbac1unified.service.ddd.application.role.RoleApplicationService;
import com.rbac.rbac1unified.service.ddd.domain.role.RoleType;
import com.rbac.rbac1unified.vo.PageVO;
import com.rbac.rbac1unified.vo.RoleDetailsVO;
import com.rbac.rbac1unified.vo.RoleSummaryVO;
import lombok.RequiredArgsConstructor;
import org.springframework.context.annotation.Profile;
import org.springframework.stereotype.Service;

/** 接入 DDD 业务用例，保持 RoleService 的共用接口契约。 */
@Service
@Profile("ddd")
@RequiredArgsConstructor
public class DddRoleService implements RoleService {

  private final RoleApplicationService roles;
  private final AuthorizationDetailsQuery authorization;

  /** {@inheritDoc} */
  @Override
  public PageVO<RoleSummaryVO> list(
      SessionUser actor, int page, int pageSize, String keyword, String roleType) {
    return call(() -> page(roles.list(operator(actor), page, pageSize, keyword, roleType == null ? null : RoleType.valueOf(roleType)), DddResponses::roleSummary));
  }

  /** {@inheritDoc} */
  @Override
  public RoleDetailsVO get(SessionUser actor, long roleId) {
    return call(() -> {
      RoleDetailsVO role = roleDetails(roles.get(operator(actor), roleId));
      return role.withAuthorization(role.status(), DddResponses.authorizationApps(authorization.role(role.id())));
    });
  }

  /** {@inheritDoc} */
  @Override
  public RoleDetailsVO create(SessionUser actor, RoleDTO input) {
    return call(() -> roleDetails(roles.create(operator(actor), roleCommand(input))));
  }

  /** {@inheritDoc} */
  @Override
  public RoleDetailsVO update(SessionUser actor, long roleId, RoleDTO input) {
    return call(() -> roleDetails(roles.update(operator(actor), roleId, roleCommand(input))));
  }

  /** {@inheritDoc} */
  @Override
  public void delete(SessionUser actor, long roleId) {
    run(() -> roles.delete(operator(actor), roleId));
  }
}
