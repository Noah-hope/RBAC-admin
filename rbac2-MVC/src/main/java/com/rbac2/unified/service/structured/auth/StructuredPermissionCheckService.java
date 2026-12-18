package com.rbac2.unified.service.structured.auth;

import com.rbac2.unified.infrastructure.persistence.entity.ApplicationEntity;
import com.rbac2.unified.infrastructure.persistence.entity.UserEntity;
import com.rbac2.unified.infrastructure.persistence.repository.ApplicationJpaRepository;
import com.rbac2.unified.infrastructure.persistence.repository.UserJpaRepository;
import com.rbac2.unified.infrastructure.security.ProtectedData;
import com.rbac2.unified.service.port.auth.PermissionCheckUseCase;
import com.rbac2.unified.service.port.auth.result.IdentityCurrentUserResult;
import com.rbac2.unified.service.port.common.CurrentIdentityGateway;
import com.rbac2.unified.service.port.common.PermissionGrantResult.AssociatedApi;
import com.rbac2.unified.service.port.common.PermissionGrantResult;
import com.rbac2.unified.service.port.error.BusinessException;
import com.rbac2.unified.service.port.user.result.UserAuthorizationResult.AssignedRole;
import com.rbac2.unified.service.port.user.result.UserAuthorizationResult;
import com.rbac2.unified.service.structured.role.StructuredGrants;
import java.util.List;
import lombok.RequiredArgsConstructor;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** 按当前会话对应的应用检查有效权限和接口访问资格。 */
@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
@ConditionalOnProperty(name = "app.backend-strategy", havingValue = "structured", matchIfMissing = true)
public class StructuredPermissionCheckService implements PermissionCheckUseCase {
  private final CurrentIdentityGateway identity;
  private final UserJpaRepository users;
  private final ApplicationJpaRepository applications;
  private final ProtectedData protection;
  private final StructuredGrants grants;

  /** 查询当前身份以及当前应用的有效权限。 */
  @Override
  public IdentityCurrentUserResult getIdentityCurrentUser() {
    UserEntity user = currentUser();
    UserAuthorizationResult result = grants.current(user, currentApplication().getId());
    return new IdentityCurrentUserResult(user.getId().toString(),
        result.roles().stream().map(AssignedRole::roleName).distinct().toList(),
        result.permissions().stream().map(PermissionGrantResult::code).toList(),
        user.getUsername(), protection.decrypt(user.getNameCiphertext()));
  }

  /** 只检查指定菜单或按钮。 */
  @Override
  public boolean checkIdentityPermission(String permission) {
    return grants.hasPermission(currentUser(), currentApplication().getId(), permission);
  }

  /** 返回当前应用内全部可调用接口标识。 */
  @Override
  public List<String> listApiAuthorities() {
    return grants.current(currentUser(), currentApplication().getId()).permissions().stream()
        .flatMap(p -> p.apis().stream())
        .map(AssociatedApi::operationId).distinct().sorted().toList();
  }

  /** 按接口标识单独鉴权。 */
  @Override
  public boolean getApiAuthority(String operationId) {
    return grants.canAccessApi(currentUser(), currentApplication().getId(), operationId);
  }

  private UserEntity currentUser() {
    UserEntity user = users.findById(identity.currentIdentity().userId())
        .orElseThrow(() -> BusinessException.unauthenticated("用户不存在"));
    protection.verify(user.getProfileMac(), protection.profile(user));
    return user;
  }

  private ApplicationEntity currentApplication() {
    return applications.findByCode(identity.currentIdentity().applicationCode())
        .orElseThrow(() -> BusinessException.unauthenticated("应用不存在"));
  }
}
