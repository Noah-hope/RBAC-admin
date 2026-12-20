package com.rbac2.unified.infrastructure.persistence.adapter.fullpower;

import com.rbac2.unified.infrastructure.persistence.entity.UserEntity;
import com.rbac2.unified.infrastructure.persistence.entity.UserRoleEntity;
import com.rbac2.unified.infrastructure.persistence.repository.UserJpaRepository;
import com.rbac2.unified.infrastructure.persistence.repository.UserRoleJpaRepository;
import com.rbac2.unified.infrastructure.security.ProtectedData;
import com.rbac2.unified.service.fullpower.domain.model.User;
import com.rbac2.unified.service.fullpower.domain.repository.UserRepository;
import com.rbac2.unified.service.port.error.BusinessException;
import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.stream.Collectors;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Repository;
import org.springframework.transaction.annotation.Transactional;

/** 用户聚合与共享数据表之间的转换。 */
@Repository("fullpowerUserRepository")
@RequiredArgsConstructor
public class JpaUserRepositoryAdapter implements UserRepository {
  private final UserJpaRepository user;
  private final UserRoleJpaRepository userRole;
  private final ProtectedData protection;

  @Override
  public Optional<User> findById(Long id) {
    return user.findById(id).map(this::restore);
  }

  /** 只取仍存在的用户 ID，查询历史日志时无需还原用户聚合。 */
  @Override
  public Set<Long> findExistingIds(Collection<Long> userIds) {
    return userIds.isEmpty() ? Set.of() : user.findExistingIds(userIds);
  }

  @Override
  public List<User> findAll() {
    return restoreAll(user.findAll());
  }

  @Override
  public List<User> findByDepartmentIds(Collection<Long> departmentIds) {
    return restoreAll(user.findByDepartmentIdInOrderByIdAsc(departmentIds));
  }

  /** 批量加载直接角色，按查询顺序校验并恢复用户聚合。 */
  private List<User> restoreAll(List<UserEntity> values) {
    if (values.isEmpty()) {
      return List.of();
    }
    List<Long> ids = values.stream().map(UserEntity::getId).toList();
    Map<Long, Set<Long>> roleIds = userRole.findByUserIdIn(ids).stream()
        .collect(Collectors.groupingBy(UserRoleEntity::getUserId,
            Collectors.mapping(UserRoleEntity::getRoleId, Collectors.toSet())));
    return values.stream().map(row -> restore(row,
        roleIds.getOrDefault(row.getId(), Set.of()))).toList();
  }

  @Override
  public Optional<User> findByUsername(String username) {
    return user.findByUsername(username).map(this::restore);
  }

  private User restore(UserEntity row) {
    return restore(row,
        userRole.findByUserIdIn(List.of(row.getId())).stream()
            .map(UserRoleEntity::getRoleId).collect(Collectors.toSet()));
  }

  private User restore(UserEntity row, Set<Long> roleIds) {
    protection.verify(row.getProfileMac(), protection.profile(row));
    protection.verify(row.getRoleSetMac(), protection.roles(row.getId(), roleIds));
    return User.restore(
        row.getId(),
        row.getUsername(),
        protection.decrypt(row.getNameCiphertext()),
        protection.decrypt(row.getPhoneCiphertext()),
        row.getPasswordHash(),
        row.getDepartmentId(),
        row.getStatus(),
        roleIds);
  }

  @Override
  @Transactional
  public User save(User value) {
    UserEntity row = value.getId() == null ? new UserEntity() : user.findById(value.getId())
        .orElseThrow(() -> BusinessException.notFound("用户不存在"));
    User previous = value.getId() == null ? null : restore(row);
    row.setUsername(value.getUsername());
    if (previous == null || !previous.getName().equals(value.getName())) {
      row.setNameCiphertext(protection.encrypt(value.getName()));
    }
    if (previous == null || !previous.getPhone().equals(value.getPhone())) {
      row.setPhoneCiphertext(protection.encrypt(value.getPhone()));
    }
    row.setPasswordHash(value.getPasswordHash());
    row.setDepartmentId(value.getDepartmentId());
    row.setStatus(value.getStatus());
    // 自增标识参与签名，首次插入后在同一事务内完成签名。
    if (previous == null) {
      row.setProfileMac(new byte[32]);
      row.setRoleSetMac(new byte[32]);
      user.save(row);
    }
    row.setProfileMac(protection.profile(row));
    row.setRoleSetMac(protection.roles(row.getId(), value.getRoleIds()));
    syncRoleIds(row.getId(), previous == null ? Set.of() : previous.getRoleIds(), value.getRoleIds());
    return restore(row);
  }

  private void syncRoleIds(Long id, Set<Long> before, Set<Long> after) {
    before.stream().filter(item -> !after.contains(item))
        .forEach(item -> userRole.deleteById(new UserRoleEntity.Key(id, item)));
    after.stream().filter(item -> !before.contains(item))
        .forEach(item -> userRole.save(new UserRoleEntity(id, item)));
  }

  @Override
  @Transactional
  public void delete(User value) {
    user.deleteById(value.getId());
  }
}
