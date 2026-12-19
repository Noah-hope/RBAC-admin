package com.rbac2.unified.service.fullpower.application.auth;

import com.rbac2.unified.service.port.auth.PermissionCheckUseCase;
import com.rbac2.unified.service.port.auth.result.IdentityCurrentUserResult;
import java.util.List;
import lombok.RequiredArgsConstructor;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** 当前会话所属应用的身份与鉴权入口。 */
@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
@ConditionalOnProperty(name = "app.backend-strategy", havingValue = "fullpower")
public class FullPowerPermissionCheckApplicationService implements PermissionCheckUseCase {

  private final PermissionCheckCatalogService catalog;

  /** 返回当前用户的统一身份、有效角色和应用内权限。 */
  @Override
  public IdentityCurrentUserResult getIdentityCurrentUser() {
    return catalog.getIdentityCurrentUser();
  }

  /** 检查当前应用的菜单或按钮权限。 */
  @Override
  public boolean checkIdentityPermission(String permission) {
    return catalog.checkIdentityPermission(permission);
  }

  /** 列出当前用户有权调用的接口标识。 */
  @Override
  public List<String> listApiAuthorities() {
    return catalog.listApiAuthorities();
  }

  /** 由接口根据用户在当前应用的有效权限判断访问资格。 */
  @Override
  public boolean getApiAuthority(String operationId) {
    return catalog.getApiAuthority(operationId);
  }
}
