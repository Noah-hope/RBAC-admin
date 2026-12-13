package com.rbac2.unified.service.fullpower.domain.repository;

import com.rbac2.unified.service.fullpower.domain.model.Role;
import com.rbac2.unified.service.fullpower.domain.model.RoleHierarchy.Endpoint;
import com.rbac2.unified.service.fullpower.domain.model.RoleHierarchy.Selection;
import com.rbac2.unified.service.fullpower.domain.model.RoleHierarchy.Snapshot;
import java.util.List;
import java.util.Map;
import java.util.Set;

/** 角色配置及关联的持久化端口。 */
public interface RoleRepository {

  /** 批量加载角色、直接权限、继承配置和权限状态。 */
  Snapshot snapshot();

  /** 按分页参数检索角色。 */
  Selection search(String keyword, String type, int page, int pageSize);

  /** 保存角色基本资料及变化的关系。 */
  long save(Role state);

  /** 只更新角色状态，保留授权配置。 */
  void changeStatus(long id, String status);

  /** 依据关联关系查找受影响的用户。 */
  List<Long> assignedUsers(Set<Long> roleIds);

  /** 查询直接分配数量。 */
  long assignedCount(long id);

  /** 是否仍有规则引用该角色。 */
  boolean referencedByConstraint(long id);

  /** 移除角色及直接权限关联。 */
  void delete(long id);

  /** 查询某组权限绑定的接口。 */
  Map<Long, List<Endpoint>> endpoints(Set<Long> permissionIds);
}
