package com.rbac2.unified.infrastructure.ddd;

import static java.util.stream.Collectors.*;

import com.rbac2.unified.infrastructure.persistence.entity.UserAccount;
import com.rbac2.unified.infrastructure.persistence.entity.UserRole;
import com.rbac2.unified.infrastructure.persistence.mapper.UserMapper;
import com.rbac2.unified.infrastructure.persistence.mapper.UserRoleMapper;
import com.rbac2.unified.infrastructure.security.AuthorizationIntegrity;
import com.rbac2.unified.infrastructure.security.DataProtection;
import com.rbac2.unified.service.ddd.domain.model.DomainPage;
import com.rbac2.unified.service.ddd.domain.model.User;
import com.rbac2.unified.service.ddd.domain.model.UserStatus;
import com.rbac2.unified.service.ddd.domain.repository.UserRepository;
import com.rbac2.unified.service.shared.ManagementFailure;
import java.util.Collection;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import lombok.RequiredArgsConstructor;
import org.springframework.context.annotation.Profile;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Component;

/** 用户聚合的数据组装：一个用户聚合对应 sys_user 和 sys_user_role 两张表。 */
@Component
@Profile("ddd")
@RequiredArgsConstructor
public class UserData implements UserRepository {

  /** 登录账号唯一约束名，与 V1__init_rbac1.sql 中的 uq_user_username 一致。 */
  private static final String USERNAME_CONSTRAINT = "uq_user_username";
  private final UserMapper users;
  private final UserRoleMapper assignments;
  private final DataProtection protection;
  private final AuthorizationIntegrity integrity;

  /** 读取组织授权校验所需的全部未删除用户。 */
  public List<User> findAll() {
    return toDomain(users.findAll().stream().filter(row -> row.getDeletedAt() == null).toList());
  }

  /** 按 ID 加载用户聚合，包括直接分配的角色。 */
  public Optional<User> findById(long id) {
    return users.findById(id).filter(row -> row.getDeletedAt() == null).map(po -> toDomain(List.of(po)).getFirst());
  }

  /** 按登录账号加载用户聚合，包括直接分配的角色。 */
  public Optional<User> findByUsername(String username) {
    return users.findByUsername(username).filter(row -> row.getDeletedAt() == null).map(po -> toDomain(List.of(po)).getFirst());
  }

  /** 按 ID 批量加载用户聚合，不存在的 ID 被忽略。 */
  public List<User> findAllById(Collection<Long> ids) {
    return toDomain(users.findAllById(ids).stream().filter(row -> row.getDeletedAt() == null).toList());
  }

  /** 按 ID 加悲观写锁加载属于某个部门的用户聚合。 */
  public List<User> findOrganizationUsersForUpdate(Collection<Long> ids) {
    return toDomain(users.findOrganizationUsersForUpdate(List.copyOf(ids)));
  }

  /** 按部门范围和关键字分页查询，再批量加载这一页用户的角色。 */
  public DomainPage<User> search(
      Collection<Long> departmentIds,
      String keyword,
      boolean includeDepartmentName,
      int page,
      int pageSize) {
    PageRequest requested = PageRequest.of(page - 1, pageSize);
    if (keyword.isBlank()) {
      Page<UserAccount> result = users.search(departmentIds, "", includeDepartmentName, requested);
      return new DomainPage<>(toDomain(result.getContent()), result.getTotalElements());
    }
    Set<Long> matchedIds = users.search(departmentIds, keyword, includeDepartmentName, Pageable.unpaged())
        .stream().map(UserAccount::getId).collect(toSet());
    String query = keyword.toLowerCase(Locale.ROOT);
    List<UserAccount> matching = users.search(departmentIds, "", false, Pageable.unpaged()).stream()
        .filter(row -> matchedIds.contains(row.getId()) || protection.name(row).toLowerCase(Locale.ROOT).contains(query))
        .toList();
    return new DomainPage<>(toDomain(matching.stream().skip(requested.getOffset()).limit(pageSize).toList()),
        matching.size());
  }

  /** 统计直接持有指定角色的用户数。 */
  public long countHolding(long roleId) {
    return assignments.countByRoleId(roleId);
  }

  /** 查询直接持有任一指定角色的用户 ID；角色集合为空时直接返回空列表。 */
  public List<Long> findIdsHoldingAny(Collection<Long> roleIds) {
    return roleIds.isEmpty() ? List.of() : assignments.findUserIdsByRoleIdIn(roleIds);
  }

  /** 撤销账号状态并保留历史标记。 */
  @Override
  public void delete(User user) {
    UserAccount row = updateAccount(user);
    row.setDeletedAt(java.time.LocalDateTime.now(java.time.ZoneOffset.UTC).withNano(0));
    protection.signProfile(row);
  }

  /** 保存用户聚合：新用户先插入账号并回填 ID，已有用户更新账号资料，再只增删发生变化的角色关联记录。 */
  public void save(User user) {
    UserAccount account = user.getId() == null ? insertAccount(user) : updateAccount(user);
    Set<Long> wanted = user.getRoleIds();
    List<UserRole> current = assignments.findByUserId(user.getId());
    Set<Long> currentIds = current.stream().map(UserRole::getRoleId).collect(toSet());
    assignments.deleteAll(current.stream().filter(a -> !wanted.contains(a.getRoleId())).toList());
    assignments.saveAll(
        wanted.stream()
            .filter(id -> !currentIds.contains(id))
            .map(id -> {
              UserRole row = new UserRole();
              row.setUserId(user.getId());
              row.setRoleId(id);
              return row;
            })
            .toList());
    integrity.signUser(account);
  }

  /**
   * 插入新账号行并回填 ID，把登录账号唯一约束冲突就地转换为业务错误。
   *
   * <p>用 saveAndFlush 在当前方法内触发约束检查。
   */
  private UserAccount insertAccount(User user) {
    UserAccount po = new UserAccount();
    po.setPasswordHash(user.getPasswordHash());
    po.setUsername(user.getUsername());
    po.setDepartmentId(user.getDepartmentId());
    po.setStatus(user.getStatus().name());
    protection.protect(po, user.getName(), user.getPhone());
    saveCheckingUsername(po);
    user.assignId(po.getId());
    protection.signProfile(po);
    return po;
  }

  /**
   * 把用户资料拷贝到已有账号行。
   *
   * <p>登录账号改变时用 saveAndFlush 就地检查唯一约束；其他字段随事务提交，不额外 flush。
   */
  private UserAccount updateAccount(User user) {
    UserAccount po = users.findById(user.getId()).orElseThrow();
    boolean usernameChanged = !po.getUsername().equals(user.getUsername());
    po.setPasswordHash(user.getPasswordHash());
    po.setUsername(user.getUsername());
    po.setDepartmentId(user.getDepartmentId());
    po.setStatus(user.getStatus().name());
    protection.protect(po, user.getName(), user.getPhone());
    if (usernameChanged) {
      saveCheckingUsername(po);
    } else {
      users.save(po);
    }
    return po;
  }

  /** 保存账号行并立即触发约束检查，登录账号重复时转换为 DUPLICATE，其他约束错误原样抛出。 */
  private void saveCheckingUsername(UserAccount po) {
    try {
      users.saveAndFlush(po);
    } catch (DataIntegrityViolationException error) {
      String message = String.valueOf(error.getMostSpecificCause().getMessage());
      if (message.toLowerCase(Locale.ROOT).contains(USERNAME_CONSTRAINT)) {
        throw new ManagementFailure(ManagementFailure.Reason.DUPLICATE, "该用户名已存在。");
      }
      throw error;
    }
  }

  /** 批量重建用户聚合：按用户 ID 一次查出角色分配。 */
  private List<User> toDomain(List<UserAccount> pos) {
    if (pos.isEmpty()) {
      return List.of();
    }
    Map<Long, Set<Long>> roles =
        assignments.findByUserIdIn(pos.stream().map(UserAccount::getId).toList()).stream()
            .collect(groupingBy(UserRole::getUserId, mapping(UserRole::getRoleId, toSet())));
    return pos.stream()
        .map(po -> {
          Set<Long> roleIds = roles.getOrDefault(po.getId(), Set.of());
          integrity.verifyUser(po, roleIds);
          return new User(
                    po.getId(),
                    po.getUsername(),
                    protection.name(po),
                    po.getDepartmentId(),
                    po.getPasswordHash(),
                    UserStatus.valueOf(po.getStatus()),
                    roleIds,
                    protection.phone(po));
        })
        .toList();
  }
}
