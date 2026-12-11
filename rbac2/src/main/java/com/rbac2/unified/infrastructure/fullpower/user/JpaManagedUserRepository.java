package com.rbac2.unified.infrastructure.fullpower.user;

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
import com.rbac2.unified.service.fullpower.domain.user.ManagedUserRepository;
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
import static com.rbac2.unified.service.shared.ManagementFailure.Reason.DUPLICATE;

/** 使用共享加密组件与 JPA 账户、角色和会话映射存取用户资料。 */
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

  @Override
  public List<ManagedUserRepository.UserProfile> inDepartments(Set<Long> departmentIds) {
    return departmentIds.isEmpty() ? List.of() : users.search(departmentIds, "", false, Pageable.unpaged())
        .stream().map(this::profile).toList();
  }

  @Override
  public Optional<ManagedUserRepository.UserProfile> find(long id) {
    return users.findById(id).filter(row -> row.getDepartmentId() != null && row.getDeletedAt() == null)
        .map(this::verified);
  }

  @Override
  public Optional<ManagedUserRepository.UserProfile> lock(long id) {
    return users.findOrganizationUsersForUpdate(List.of(id)).stream().findFirst().map(this::verified);
  }

  @Override
  public Map<Long, List<Assignment>> assignments(List<Long> userIds) {
    if (userIds.isEmpty()) {
      return Map.of();
    }
    return roles.findAssignedRoles(userIds).stream().collect(Collectors.groupingBy(UserRoleRow::getUserId,
        Collectors.mapping(role -> new Assignment(role.getId(), role.getName(), role.getRoleType()), Collectors.toList())));
  }

  @Override
  public ManagedUserRepository.UserProfile create(ManagedUserRepository.UserProfile profile, String passwordHash) {
    UserAccount row = new UserAccount();
    row.setPasswordHash(passwordHash);
    write(row, profile);
    integrity.signUser(row);
    return profile(row);
  }

  @Override
  public void save(ManagedUserRepository.UserProfile profile) {
    write(users.findById(profile.id()).orElseThrow(), profile);
  }

  @Override
  public void setDepartmentAdministrator(long id, boolean enabled) {
    long role = roles.findByRoleType(Role.DEPARTMENT_ADMIN).getId();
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

  @Override
  public void revokeSessions(long id) {
    sessions.revokeAllForUser(id);
  }

  private void write(UserAccount row, ManagedUserRepository.UserProfile profile) {
    row.setUsername(profile.username());
    row.setDepartmentId(profile.departmentId());
    row.setStatus(profile.status());
    protection.protect(row, profile.name(), profile.phone());
    try {
      users.saveAndFlush(row);
    } catch (DataIntegrityViolationException error) {
      if (UniqueConstraints.violated(error, "uq_user_username")) {
        throw new ManagementFailure(DUPLICATE, "该用户名已存在。");
      }
      throw error;
    }
  }

  private ManagedUserRepository.UserProfile verified(UserAccount row) {
    integrity.verifyUser(row);
    return profile(row);
  }

  private ManagedUserRepository.UserProfile profile(UserAccount row) {
    return new ManagedUserRepository.UserProfile(row.getId(), row.getUsername(), protection.name(row),
        protection.phone(row), row.getDepartmentId(), row.getStatus());
  }
}
