package com.rbac2.unified.infrastructure.security;

import com.rbac2.unified.service.port.auth.PermissionCheckUseCase;
import com.rbac2.unified.service.port.common.Authorization;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

/** 内部授权与接入应用共用当前会话的鉴权逻辑。 */
@Component
@RequiredArgsConstructor
public class SecurityAuthorization implements Authorization {

  private final PermissionCheckUseCase permissionCheck;

  @Override
  public boolean hasPermission(String permissionCode) {
    return permissionCheck.checkIdentityPermission(permissionCode);
  }

  @Override
  public boolean canAccessApi(String operationId) {
    return permissionCheck.getApiAuthority(operationId);
  }
}
