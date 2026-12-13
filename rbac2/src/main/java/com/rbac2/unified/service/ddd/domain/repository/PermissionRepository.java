package com.rbac2.unified.service.ddd.domain.repository;

import com.rbac2.unified.service.ddd.domain.model.Permission;
import com.rbac2.unified.service.ddd.domain.model.PermissionCatalog;
import com.rbac2.unified.service.ddd.domain.model.PermissionDefinition;
import java.util.Collection;
import java.util.List;
import java.util.Optional;

/** Permission 聚合及其领域视图的仓储端口。 */
public interface PermissionRepository {
  /** 一次读取全部权限，重建为领域层的权限目录。 */
  PermissionCatalog loadCatalog();

  /** 按 ID 读取权限聚合。 */
  Optional<PermissionDefinition> findById(long id);

  /** 读取指定应用下的权限聚合。 */
  Optional<PermissionDefinition> findInApplication(long applicationId, long id);

  /** 读取应用的全部权限聚合，按 ID 升序。 */
  List<PermissionDefinition> findByApplication(long applicationId);

  /** 先从关联表找出权限 ID，再批量重建权限聚合，按 ID 升序。 */
  List<PermissionDefinition> findLinkedToApis(Collection<Long> apiIds);

  /**
   * 按聚合整体保存权限：新权限保存后回填 ID，接口关联只增删发生变化的记录。
   *
   * <p>修改标识时 UPDATE 在事务提交时才执行，因此用 saveAndFlush 在当前方法内触发唯一约束检查。
   */
  void save(PermissionDefinition permission);

  /** 删除无授权引用的权限聚合和它的接口关联。 */
  void delete(PermissionDefinition permission);
}
