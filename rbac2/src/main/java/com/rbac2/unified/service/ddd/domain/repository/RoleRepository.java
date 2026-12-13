package com.rbac2.unified.service.ddd.domain.repository;

import com.rbac2.unified.service.ddd.domain.model.DomainPage;
import com.rbac2.unified.service.ddd.domain.model.Role;
import com.rbac2.unified.service.ddd.domain.model.RoleHierarchy;
import com.rbac2.unified.service.ddd.domain.model.RoleType;
import java.util.List;
import java.util.Optional;

/** Role 聚合及其领域视图的仓储端口。 */
public interface RoleRepository {
  /** 按 ID 加载角色聚合，包括直接权限和父角色。 */
  Optional<Role> findById(long id);

  /** 按 ID 加悲观写锁加载角色聚合。 */
  Optional<Role> findForUpdate(long id);

  /** 按角色类型加载预置管理员角色聚合。 */
  Optional<Role> findByType(RoleType type);

  /** 加载全部角色聚合；关联表各读一次，避免逐个角色查询。 */
  List<Role> findAll();

  /** 按名称关键字和角色类型分页查询，页码从 1 开始；类型为 null 时不按类型过滤。 */
  DomainPage<Role> search(String keyword, RoleType type, int page, int pageSize);

  /**
   * 按聚合整体保存角色：新角色保存后回填 ID，权限和父角色关联只增删发生变化的记录。
   */
  void save(Role role);

  /** 删除角色及其直接权限关联。 */
  void delete(Role role);

  /** 判断角色是否仍被约束规则引用。 */
  boolean referencedByRule(long id);

  /** 由持久化数据重建当前角色继承图，规则由领域对象执行。 */
  RoleHierarchy loadHierarchy();
}
