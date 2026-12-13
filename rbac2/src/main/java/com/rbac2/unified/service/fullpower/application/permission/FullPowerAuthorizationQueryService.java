package com.rbac2.unified.service.fullpower.application.permission;

import com.rbac2.unified.service.fullpower.application.role.RoleCatalogService;
import com.rbac2.unified.service.fullpower.domain.model.AccountAuthorization.Details;
import com.rbac2.unified.service.port.permission.AuthorizationQueryUseCase;
import com.rbac2.unified.service.port.permission.result.AuthorizationResult.UserDetails;
import com.rbac2.unified.service.shared.SessionUser;
import lombok.RequiredArgsConstructor;
import org.springframework.context.annotation.Primary;
import org.springframework.context.annotation.Profile;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** 查询管理范围内用户的直接角色、继承角色与授权来源。 */
@Service
@Primary
@Profile("fullpower")
@RequiredArgsConstructor
public class FullPowerAuthorizationQueryService implements AuthorizationQueryUseCase {
  private final PermissionDirectoryCatalogService catalog;
  private final RoleCatalogService roles;

  /** 保留已配置但因停用而暂未生效的角色和权限。 */
  @Override
  @Transactional(readOnly = true)
  public UserDetails user(SessionUser actor, long userId) {
    Details details = catalog.accounts().user(actor, userId);
    return catalog.toResult(details, roles.toResult(details.authorization()));
  }
}
