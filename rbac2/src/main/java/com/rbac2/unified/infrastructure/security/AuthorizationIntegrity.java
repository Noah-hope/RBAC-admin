package com.rbac2.unified.infrastructure.security;

import com.rbac2.unified.infrastructure.persistence.entity.Role;
import com.rbac2.unified.infrastructure.persistence.entity.RolePermission;
import com.rbac2.unified.infrastructure.persistence.entity.UserAccount;
import com.rbac2.unified.infrastructure.persistence.entity.UserRole;
import com.rbac2.unified.infrastructure.persistence.mapper.RolePermissionMapper;
import com.rbac2.unified.infrastructure.persistence.mapper.UserRoleMapper;
import com.rbac2.unified.service.port.auth.gateway.RolePermissionIntegrity;
import com.rbac2.unified.service.port.auth.gateway.UserRoleIntegrity;
import java.util.Collection;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

/** 校验并维护每个主体的直接授权签名。 */
@Service
@RequiredArgsConstructor
public class AuthorizationIntegrity implements UserRoleIntegrity<UserAccount>, RolePermissionIntegrity<Role> {
  private static final String USER_ROLES = "user-roles";
  private static final String ROLE_PERMISSIONS = "role-permissions";

  private final DataProtection protection;
  private final UserRoleMapper assignments;
  private final RolePermissionMapper grants;

  /** 在合法授权变更前或读取时确认用户角色关系。 */
  @Override
  public void verifyUser(UserAccount user) {
    verifyUser(user, userRoles(user.getId()));
  }

  /** 使用已加载集合验证用户角色签名。 */
  @Override
  public void verifyUser(UserAccount user, Collection<Long> ids) {
    protection.verify(user.getRoleSetMac(), protection.relationMac(USER_ROLES, user.getId(), ids));
  }

  /** 正常变更后与角色关联一同保存签名。 */
  @Override
  public void signUser(UserAccount user) {
    user.setRoleSetMac(protection.relationMac(USER_ROLES, user.getId(), userRoles(user.getId())));
  }

  /** 在合法权限变更前或读取时验证角色直接权限。 */
  public void verifyRole(Role role, Collection<Long> ids) {
    protection.verify(role.getPermissionSetMac(),
        protection.relationMac(ROLE_PERMISSIONS, role.getId(), ids));
  }

  /** 写入权限后保存同一事务的签名。 */
  @Override
  public void signRole(Role role) {
    role.setPermissionSetMac(protection.relationMac(ROLE_PERMISSIONS, role.getId(),
        grants.findByRoleIdOrderByPermissionIdAsc(role.getId()).stream().map(RolePermission::getPermissionId).toList()));
  }

  private Collection<Long> userRoles(long id) {
    return assignments.findByUserId(id).stream().map(UserRole::getRoleId).toList();
  }
}
