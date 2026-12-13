package com.rbac2.unified.infrastructure.fullpower.user;

import com.rbac2.unified.infrastructure.persistence.entity.UserAccount;
import com.rbac2.unified.infrastructure.persistence.entity.UserRole;
import com.rbac2.unified.infrastructure.persistence.mapper.RoleMapper;
import com.rbac2.unified.infrastructure.persistence.mapper.UserMapper;
import com.rbac2.unified.infrastructure.persistence.mapper.UserRoleMapper;
import com.rbac2.unified.infrastructure.security.AuthorizationIntegrity;
import com.rbac2.unified.infrastructure.security.DataProtection;
import com.rbac2.unified.service.fullpower.domain.model.RoleAssignmentChange;
import com.rbac2.unified.service.fullpower.domain.model.User;
import com.rbac2.unified.service.fullpower.domain.model.User.AssignedRole;
import com.rbac2.unified.service.fullpower.domain.model.UserStatus;
import com.rbac2.unified.service.fullpower.domain.repository.UserRoleRepository;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;
import lombok.RequiredArgsConstructor;
import org.springframework.context.annotation.Profile;
import org.springframework.stereotype.Repository;

/** 复用组织用户锁、直接角色关联和授权完整性保护。 */
@Repository
@Profile("fullpower")
@RequiredArgsConstructor
public class JpaUserRoleRepository implements UserRoleRepository {
  private final UserMapper users;
  private final RoleMapper roles;
  private final UserRoleMapper assignments;
  private final AuthorizationIntegrity integrity;
  private final DataProtection protection;

  /** 加锁后校验全部直接角色签名，恢复为纯数据 {@link User} 列表，由目录服务附加协作依赖。 */
  @Override
  public List<User> lockUsers(List<Long> ids) {
    List<UserAccount> targets = users.findOrganizationUsersForUpdate(ids);
    if (targets.isEmpty()) {
      return List.of();
    }
    Map<Long, Set<Long>> current = assignments.findByUserIdIn(ids).stream()
        .collect(Collectors.groupingBy(
            UserRole::getUserId,
            Collectors.mapping(UserRole::getRoleId, Collectors.toSet())));
    return targets.stream().map(user -> {
      Set<Long> directRoles = current.getOrDefault(user.getId(), Set.of());
      integrity.verifyUser(user, directRoles);
      return User.restore(
          user.getId(),
          user.getUsername(),
          protection.name(user),
          protection.phone(user),
          user.getDepartmentId(),
          user.getPasswordHash(),
          UserStatus.valueOf(user.getStatus()),
          directRoles,
          null);
    }).toList();
  }

  /** 批量加载待选角色。 */
  @Override
  public List<AssignedRole> findRoles(Set<Long> ids) {
    return roles.findAllById(ids).stream()
        .map(role -> new AssignedRole(
            role.getId(),
            role.getName(),
            com.rbac2.unified.infrastructure.persistence.entity.Role.BUSINESS.equals(role.getRoleType())))
        .toList();
  }

  /** 对业务角色关联写入差异并更新角色集合签名。 */
  @Override
  public void replace(long userId, RoleAssignmentChange change) {
    assignments.deleteAllById(change.removed().stream().map(id -> new UserRole.Key(userId, id)).toList());
    assignments.saveAll(change.added().stream().map(id -> link(userId, id)).toList());
    integrity.signUser(users.findById(userId).orElseThrow());
  }

  private UserRole link(long user, long role) {
    UserRole row = new UserRole();
    row.setUserId(user);
    row.setRoleId(role);
    return row;
  }
}
