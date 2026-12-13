package com.rbac2.unified.infrastructure.fullpower.user;

import static com.rbac2.unified.service.shared.ManagementFailure.Reason.DUPLICATE;

import com.rbac2.unified.infrastructure.persistence.UniqueConstraints;
import com.rbac2.unified.infrastructure.persistence.entity.Role;
import com.rbac2.unified.infrastructure.persistence.entity.UserAccount;
import com.rbac2.unified.infrastructure.persistence.entity.UserRole;
import com.rbac2.unified.infrastructure.persistence.mapper.RoleMapper;
import com.rbac2.unified.infrastructure.persistence.mapper.RoleMapper.UserRoleRow;
import com.rbac2.unified.infrastructure.persistence.mapper.SessionMapper;
import com.rbac2.unified.infrastructure.persistence.mapper.UserMapper;
import com.rbac2.unified.infrastructure.persistence.mapper.UserRoleMapper;
import com.rbac2.unified.infrastructure.security.AuthorizationIntegrity;
import com.rbac2.unified.infrastructure.security.DataProtection;
import com.rbac2.unified.service.fullpower.domain.model.User;
import com.rbac2.unified.service.fullpower.domain.model.User.Assignment;
import com.rbac2.unified.service.fullpower.domain.model.UserStatus;
import com.rbac2.unified.service.fullpower.domain.repository.ManagedUserRepository;
import com.rbac2.unified.service.shared.ManagementFailure;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.stream.Collectors;
import lombok.RequiredArgsConstructor;
import org.springframework.context.annotation.Profile;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Repository;

/** FullPower 用户仓储的 JPA Adapter：直接恢复与保存 {@link User}，由目录服务附加协作依赖。 */
@Repository
@Profile("fullpower")
@RequiredArgsConstructor
public class JpaManagedUserRepository implements ManagedUserRepository {
  private final UserMapper users;
  private final RoleMapper roles;
  private final UserRoleMapper userRoles;
  private final SessionMapper sessions;
  private final DataProtection protection;
  private final AuthorizationIntegrity integrity;

  /** 按登录名还原账号及直接角色。 */
  @Override
  public Optional<User> findByUsername(String username) {
    return users.findByUsername(username)
        .filter(row -> row.getDeletedAt() == null)
        .map(this::verifiedUser);
  }

  /** 批量恢复指定部门内的用户。 */
  @Override
  public List<User> inDepartments(Set<Long> departmentIds) {
    if (departmentIds.isEmpty()) {
      return List.of();
    }
    List<UserAccount> rows = users.search(departmentIds, "", false, Pageable.unpaged()).getContent();
    if (rows.isEmpty()) {
      return List.of();
    }
    Map<Long, Set<Long>> roleMap = userRoles.findByUserIdIn(rows.stream().map(UserAccount::getId).toList()).stream()
        .collect(Collectors.groupingBy(
            UserRole::getUserId,
            Collectors.mapping(UserRole::getRoleId, Collectors.toSet())));
    return rows.stream()
        .map(row -> restore(row, roleMap.getOrDefault(row.getId(), Set.of())))
        .toList();
  }

  /** 读取仍在组织中的账号。 */
  @Override
  public Optional<User> find(long id) {
    return users.findById(id)
        .filter(row -> row.getDepartmentId() != null && row.getDeletedAt() == null)
        .map(this::verifiedUser);
  }

  /** 锁定并读取待修改的用户。 */
  @Override
  public Optional<User> lock(long id) {
    return users.findOrganizationUsersForUpdate(List.of(id)).stream()
        .findFirst()
        .map(this::verifiedUser);
  }

  /** 批量加载用户角色和管理身份。 */
  @Override
  public Map<Long, List<Assignment>> assignments(List<Long> userIds) {
    if (userIds.isEmpty()) {
      return Map.of();
    }
    return roles.findAssignedRoles(userIds).stream().collect(Collectors.groupingBy(
        UserRoleRow::getUserId,
        Collectors.mapping(
            role -> new Assignment(role.getId(), role.getName(), role.getRoleType()),
            Collectors.toList())));
  }

  /** 定位预置部门管理员角色。 */
  @Override
  public long departmentAdminRoleId() {
    return roles.findByRoleType(Role.DEPARTMENT_ADMIN).getId();
  }

  /** 保存新账号及完整性签名。 */
  @Override
  public long create(User user) {
    UserAccount row = new UserAccount();
    row.setPasswordHash(user.getPasswordHash());
    write(row, user);
    integrity.signUser(row);
    return row.getId();
  }

  /** 更新用户资料与完整性签名。 */
  @Override
  public void save(User user) {
    UserAccount row = users.findById(user.getId()).orElseThrow();
    if (user.getPasswordHash() != null) {
      row.setPasswordHash(user.getPasswordHash());
    }
    write(row, user);
  }

  /** 保存升级后的密码摘要。 */
  @Override
  public void upgradePassword(long userId, String digest) {
    UserAccount row = users.findById(userId).orElseThrow();
    row.setPasswordHash(digest);
    protection.signProfile(row);
  }

  /** 更新部门管理身份。 */
  @Override
  public void setDepartmentAdministrator(long id, boolean enabled) {
    long role = departmentAdminRoleId();
    if (enabled) {
      UserRole assignment = new UserRole();
      assignment.setUserId(id);
      assignment.setRoleId(role);
      userRoles.save(assignment);
    } else {
      userRoles.deleteById(new UserRole.Key(id, role));
    }
    integrity.signUser(users.findById(id).orElseThrow());
  }

  /** 撤销指定用户的全部会话。 */
  @Override
  public void revokeSessions(long id) {
    sessions.revokeAllForUser(id);
  }

  private void write(UserAccount row, User user) {
    row.setUsername(user.getUsername());
    row.setDepartmentId(user.getDepartmentId());
    row.setStatus(user.getStatus().name());
    protection.protect(row, user.getName(), user.getPhone());
    try {
      users.saveAndFlush(row);
    } catch (DataIntegrityViolationException error) {
      if (UniqueConstraints.violated(error, "uq_user_username")) {
        throw new ManagementFailure(DUPLICATE, "该用户名已存在。");
      }
      throw error;
    }
  }

  private User verifiedUser(UserAccount row) {
    Set<Long> directRoles = userRoles.findByUserId(row.getId()).stream()
        .map(UserRole::getRoleId)
        .collect(Collectors.toSet());
    integrity.verifyUser(row, directRoles);
    return restore(row, directRoles);
  }

  private User restore(UserAccount row, Set<Long> directRoles) {
    return User.restore(
        row.getId(),
        row.getUsername(),
        protection.name(row),
        protection.phone(row),
        row.getDepartmentId(),
        row.getPasswordHash(),
        UserStatus.valueOf(row.getStatus()),
        directRoles,
        null);
  }
}
