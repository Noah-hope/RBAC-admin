package com.rbac2.unified.service.structured.user;

import com.rbac2.unified.infrastructure.persistence.entity.UserEntity;
import com.rbac2.unified.infrastructure.persistence.entity.UserRoleEntity;
import com.rbac2.unified.infrastructure.persistence.repository.DepartmentJpaRepository;
import com.rbac2.unified.infrastructure.persistence.repository.SessionJpaRepository;
import com.rbac2.unified.infrastructure.persistence.repository.UserJpaRepository;
import com.rbac2.unified.infrastructure.persistence.repository.UserRoleJpaRepository;
import com.rbac2.unified.infrastructure.security.ProtectedData;
import com.rbac2.unified.service.port.common.Authorization;
import com.rbac2.unified.service.port.common.CurrentIdentityGateway;
import com.rbac2.unified.service.port.common.PageResult;
import com.rbac2.unified.service.port.common.PasswordHasher;
import com.rbac2.unified.service.port.common.ResourceStatus;
import com.rbac2.unified.service.port.error.BusinessException;
import com.rbac2.unified.service.port.user.AssignmentAction;
import com.rbac2.unified.service.port.user.UserUseCase;
import com.rbac2.unified.service.port.user.command.BatchAssignRolesCommand;
import com.rbac2.unified.service.port.user.command.CreateUserCommand;
import com.rbac2.unified.service.port.user.command.UpdateUserCommand;
import com.rbac2.unified.service.port.user.query.ListUsersQuery;
import com.rbac2.unified.service.port.user.query.PreviewMyAccessQuery;
import com.rbac2.unified.service.port.user.result.AccessPreviewResult;
import com.rbac2.unified.service.port.user.result.AssignmentResult;
import com.rbac2.unified.service.port.user.result.UserAuthorizationResult;
import com.rbac2.unified.service.port.user.result.UserResult;
import com.rbac2.unified.service.structured.constraint.StructuredConstraints;
import com.rbac2.unified.service.structured.department.DepartmentScope;
import com.rbac2.unified.service.structured.role.StructuredGrants;
import java.util.Collection;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;
import lombok.RequiredArgsConstructor;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** 结构化用户管理，统一在事务内校验管理范围、签名和授权变更。 */
@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
@ConditionalOnProperty(name = "app.backend-strategy", havingValue = "structured", matchIfMissing = true)
public class StructuredUserService implements UserUseCase {
  private final DepartmentScope scopeReader;
  private final Authorization authorization;
  private final CurrentIdentityGateway identity;
  private final UserJpaRepository userRepository;
  private final UserRoleJpaRepository userRoleRepository;
  private final DepartmentJpaRepository departmentRepository;
  private final SessionJpaRepository sessionRepository;
  private final PasswordHasher passwords;
  private final ProtectedData protection;
  private final StructuredGrants grants;
  private final StructuredConstraints constraints;

  @Override
  public PageResult<UserResult> listUsers(ListUsersQuery query) {
    Set<Long> scope = managementScope("listUsers");
    if (query.departmentId() != null) {
      requireCovered(scope, query.departmentId());
      scope = query.includeChildren() ? scopeReader.subtree(query.departmentId()) : Set.of(query.departmentId());
    }
    List<UserEntity> candidates = userRepository.findByDepartmentIdInOrderByIdAsc(scope);
    Map<Long, Set<Long>> direct = verifiedAssignments(candidates);
    String keyword = query.keyword() == null ? "" : query.keyword().toLowerCase(Locale.ROOT);
    List<UserEntity> matches = candidates.stream()
        .filter(user -> query.status() == null || user.getStatus() == query.status())
        .filter(user -> query.roleId() == null || direct.get(user.getId()).contains(query.roleId()))
        .filter(user -> keyword.isEmpty() || user.getUsername().toLowerCase(Locale.ROOT).contains(keyword)
            || protection.decrypt(user.getNameCiphertext()).toLowerCase(Locale.ROOT).contains(keyword))
        .toList();
    long offset = Math.min(query.page() - 1, matches.size()) * query.pageSize();
    return new PageResult<>(query.page(), query.pageSize(), matches.size(),
        matches.stream().skip(offset).limit(query.pageSize())
            .map(user -> result(user, direct.get(user.getId()))).toList());
  }

  @Override
  @Transactional
  public UserResult createUser(CreateUserCommand command) {
    requireCovered(managementScope("createUser"), command.departmentId());
    requireAvailable(command.username(), null);
    UserEntity user = new UserEntity();
    user.setUsername(command.username());
    user.setNameCiphertext(protection.encrypt(command.name()));
    user.setPhoneCiphertext(protection.encrypt(command.phone()));
    user.setDepartmentId(command.departmentId());
    user.setPasswordHash(passwords.hash(command.initialPassword()));
    user.setStatus(ResourceStatus.ACTIVE);
    // 自增主键参与两项签名，首次插入后在同一事务内补齐。
    user.setProfileMac(new byte[32]);
    user.setRoleSetMac(new byte[32]);
    userRepository.save(user);
    user.setProfileMac(protection.profile(user));
    user.setRoleSetMac(protection.roles(user.getId(), Set.of()));
    return result(user, Set.of());
  }

  @Override
  public UserResult getUser(Long userId) {
    UserEntity user = managedUser(managementScope("getUser"), userId);
    return result(user, roles(user));
  }

  @Override
  @Transactional
  public UserResult updateUser(Long userId, UpdateUserCommand command) {
    Set<Long> scope = managementScope("updateUser");
    UserEntity user = managedUser(scope, userId);
    requireCovered(scope, command.departmentId());
    requireAvailable(command.username(), userId);
    Set<Long> direct = roles(user);
    user.setDepartmentId(command.departmentId());
    user.setUsername(command.username());
    if (!command.name().equals(protection.decrypt(user.getNameCiphertext()))) {
      user.setNameCiphertext(protection.encrypt(command.name()));
    }
    if (!command.phone().equals(protection.decrypt(user.getPhoneCiphertext()))) {
      user.setPhoneCiphertext(protection.encrypt(command.phone()));
    }
    user.setProfileMac(protection.profile(user));
    return result(user, direct);
  }

  @Override
  @Transactional
  public void deleteUser(Long userId) {
    UserEntity user = managedUser(managementScope("deleteUser"), userId);
    if (!roles(user).isEmpty()) {
      throw BusinessException.conflict("请先解除用户的全部直接角色");
    }
    sessionRepository.deleteByUserId(userId);
    userRepository.delete(user);
  }

  @Override
  @Transactional
  public UserResult changeUserStatus(Long userId, ResourceStatus status) {
    UserEntity user = managedUser(managementScope("changeUserStatus"), userId);
    Set<Long> direct = roles(user);
    if (status != user.getStatus()) {
      validateChanges(Map.of(userId, status == ResourceStatus.ACTIVE ? direct : Set.of()));
      user.setStatus(status);
      user.setProfileMac(protection.profile(user));
    }
    return result(user, direct);
  }

  @Override
  @Transactional
  public UserResult replaceUserRoles(Long userId, List<Long> roleIds) {
    UserEntity user = managedUser(managementScope("replaceUserRoles"), userId);
    Set<Long> before = roles(user);
    Set<Long> after = Set.copyOf(roleIds);
    grants.requireRoles(after);
    if (!before.equals(after)) {
      validateChanges(Map.of(userId, user.getStatus() == ResourceStatus.ACTIVE ? after : Set.of()));
      saveRoles(user, before, after);
    }
    return result(user, after);
  }

  @Override
  @Transactional
  public AssignmentResult batchAssignRoles(BatchAssignRolesCommand command) {
    Set<Long> scope = managementScope("batchAssignRoles");
    Map<Long, UserEntity> targets = userRepository.findAllById(command.userIds()).stream()
        .collect(Collectors.toMap(UserEntity::getId, user -> user));
    Map<Long, Set<Long>> before = verifiedAssignments(targets.values());
    Map<Long, Set<Long>> changes = new LinkedHashMap<>();
    Map<Long, Set<Long>> active = new HashMap<>();
    for (Long id : command.userIds()) {
      UserEntity user = targets.get(id);
      if (user == null) {
        throw BusinessException.notFound("用户不存在");
      }
      requireCovered(scope, user.getDepartmentId());
      Set<Long> after = new HashSet<>(before.get(id));
      boolean changed = command.action() == AssignmentAction.GRANT
          ? after.addAll(command.roleIds()) : after.removeAll(command.roleIds());
      if (changed) {
        changes.put(id, after);
        active.put(id, user.getStatus() == ResourceStatus.ACTIVE ? after : Set.of());
      }
    }
    grants.requireRoles(Set.copyOf(command.roleIds()));
    validateChanges(active);
    changes.forEach((id, after) -> saveRoles(targets.get(id), before.get(id), after));
    return new AssignmentResult(List.copyOf(changes.keySet()));
  }

  @Override
  public UserAuthorizationResult getUserAuthorization(Long userId, Long applicationId) {
    UserEntity user = managedUser(managementScope("getUserAuthorization"), userId);
    return grants.describe(user, roles(user), applicationId, true);
  }

  @Override
  public UserAuthorizationResult getMyAuthorization(Long applicationId) {
    UserEntity user = requireUser(identity.currentIdentity().userId());
    return grants.describe(user, roles(user), applicationId, false);
  }

  @Override
  public AccessPreviewResult previewMyAccess(PreviewMyAccessQuery query) {
    UserEntity user = requireUser(identity.currentIdentity().userId());
    return grants.preview(user, roles(user), query);
  }

  private void requireAvailable(String username, Long exceptId) {
    if (userRepository.findByUsername(username).filter(user -> !user.getId().equals(exceptId)).isPresent()) {
      throw BusinessException.conflict("用户名已存在");
    }
  }

  private Set<Long> managementScope(String operationId) {
    if (!authorization.canAccessApi(operationId)) {
      throw BusinessException.forbidden("无权执行该用户操作");
    }
    return scopeReader.subtree(requireUser(identity.currentIdentity().userId()).getDepartmentId());
  }

  private void requireCovered(Set<Long> scope, Long departmentId) {
    if (!scope.contains(departmentId)) {
      if (!departmentRepository.existsById(departmentId)) {
        throw BusinessException.notFound("部门不存在");
      }
      throw BusinessException.forbidden("超出用户管理范围");
    }
  }

  private UserEntity managedUser(Set<Long> scope, Long id) {
    UserEntity user = requireUser(id);
    requireCovered(scope, user.getDepartmentId());
    return user;
  }

  private UserEntity requireUser(Long id) {
    UserEntity user = userRepository.findById(id).orElseThrow(() -> BusinessException.notFound("用户不存在"));
    protection.verify(user.getProfileMac(), protection.profile(user));
    return user;
  }

  private Set<Long> roles(UserEntity user) {
    return verifiedRoles(List.of(user)).get(user.getId());
  }

  private Map<Long, Set<Long>> verifiedAssignments(Collection<UserEntity> users) {
    users.forEach(user -> protection.verify(user.getProfileMac(), protection.profile(user)));
    return verifiedRoles(users);
  }

  private Map<Long, Set<Long>> verifiedRoles(Collection<UserEntity> users) {
    Map<Long, Set<Long>> assignments = new HashMap<>();
    for (UserEntity user : users) {
      assignments.put(user.getId(), new HashSet<>());
    }
    if (!assignments.isEmpty()) {
      for (UserRoleEntity link : userRoleRepository.findByUserIdIn(assignments.keySet())) {
        assignments.get(link.getUserId()).add(link.getRoleId());
      }
      users.forEach(user -> protection.verify(user.getRoleSetMac(),
          protection.roles(user.getId(), assignments.get(user.getId()))));
    }
    return assignments;
  }

  private void validateChanges(Map<Long, Set<Long>> changes) {
    if (!changes.isEmpty()) {
      constraints.validateUserRoleChanges(changes);
    }
  }

  private void saveRoles(UserEntity user, Set<Long> before, Set<Long> after) {
    Long id = user.getId();
    before.stream().filter(role -> !after.contains(role))
        .forEach(role -> userRoleRepository.deleteById(new UserRoleEntity.Key(id, role)));
    after.stream().filter(role -> !before.contains(role))
        .forEach(role -> userRoleRepository.save(new UserRoleEntity(id, role)));
    user.setRoleSetMac(protection.roles(id, after));
  }

  private UserResult result(UserEntity user, Set<Long> direct) {
    return new UserResult(user.getId(), user.getStatus(), user.getUsername(),
        protection.decrypt(user.getNameCiphertext()), protection.decrypt(user.getPhoneCiphertext()),
        user.getDepartmentId(), direct.stream().sorted().toList());
  }
}
