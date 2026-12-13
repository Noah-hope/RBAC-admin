package com.rbac2.unified.service.ddd.domain.repository;

import com.rbac2.unified.service.ddd.domain.model.DomainPage;
import com.rbac2.unified.service.ddd.domain.model.User;
import java.util.Collection;
import java.util.List;
import java.util.Optional;

/** User 聚合及其领域视图的仓储端口。 */
public interface UserRepository {
  /** 读取组织授权校验所需的全部未删除用户。 */
  List<User> findAll();

  /** 按 ID 加载用户聚合，包括直接分配的角色。 */
  Optional<User> findById(long id);

  /** 按登录账号加载用户聚合，包括直接分配的角色。 */
  Optional<User> findByUsername(String username);

  /** 按 ID 批量加载用户聚合，不存在的 ID 被忽略。 */
  List<User> findAllById(Collection<Long> ids);

  /** 按 ID 加悲观写锁加载属于某个部门的用户聚合。 */
  List<User> findOrganizationUsersForUpdate(Collection<Long> ids);

  /** 按部门范围和关键字分页查询，再批量加载这一页用户的角色。 */
  DomainPage<User> search(
      Collection<Long> departmentIds,
      String keyword,
      boolean includeDepartmentName,
      int page,
      int pageSize);

  /** 统计直接持有指定角色的用户数。 */
  long countHolding(long roleId);

  /** 查询直接持有任一指定角色的用户 ID；角色集合为空时直接返回空列表。 */
  List<Long> findIdsHoldingAny(Collection<Long> roleIds);

  /** 保存用户聚合：新用户先插入账号并回填 ID，已有用户更新账号资料，再只增删发生变化的角色关联记录。 */
  void save(User user);

  /** 保留账号历史的逻辑删除。 */
  void delete(User user);
}
