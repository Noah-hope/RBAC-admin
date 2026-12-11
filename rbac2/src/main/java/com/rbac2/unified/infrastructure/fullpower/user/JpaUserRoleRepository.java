package com.rbac2.unified.infrastructure.fullpower.user;

import com.rbac2.unified.infrastructure.persistence.entity.UserAccount;
import com.rbac2.unified.infrastructure.persistence.entity.UserRole;
import com.rbac2.unified.infrastructure.persistence.mapper.RoleMapper;
import com.rbac2.unified.infrastructure.persistence.mapper.UserMapper;
import com.rbac2.unified.infrastructure.persistence.mapper.UserRoleMapper;
import com.rbac2.unified.infrastructure.security.AuthorizationIntegrity;
import com.rbac2.unified.infrastructure.security.DataProtection;
import com.rbac2.unified.service.fullpower.domain.user.UserRoleRepository;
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

  /** 加锁后校验直接角色签名，同时生成可审计的用户快照。 */
  @Override
  public List<User> lockUsers(List<Long> ids) {
    List<UserAccount> targets = users.findOrganizationUsersForUpdate(ids);
    Map<Long, Set<Long>> current = assignments.findBusinessAssignments(ids).stream()
        .collect(Collectors.groupingBy(UserRole::getUserId,
            Collectors.mapping(UserRole::getRoleId, Collectors.toSet())));
    return targets.stream().map(user -> {
      integrity.verifyUser(user);
      return new User(user.getId(), protection.name(user), user.getDepartmentId(),
          current.getOrDefault(user.getId(), Set.of()));
    }).toList();
  }

  /** 批量加载待选角色。 */
  @Override
  public List<Role> findRoles(Set<Long> ids) {
    return roles.findAllById(ids).stream().map(role -> new Role(role.getId(), role.getName(),
        com.rbac2.unified.infrastructure.persistence.entity.Role.BUSINESS.equals(role.getRoleType()))).toList();
  }

  /** 对业务角色关联写入差异并更新角色集合签名。 */
  @Override
  public void replace(User user, Set<Long> selected) {
    assignments.deleteAllById(user.roles().stream().filter(id -> !selected.contains(id))
        .map(id -> new UserRole.Key(user.id(), id)).toList());
    assignments.saveAll(selected.stream().filter(id -> !user.roles().contains(id))
        .map(id -> link(user.id(), id)).toList());
    integrity.signUser(users.findById(user.id()).orElseThrow());
  }

  private UserRole link(long user, long role) {
    UserRole row = new UserRole();
    row.setUserId(user);
    row.setRoleId(role);
    return row;
  }
}
