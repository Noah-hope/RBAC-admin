package com.rbac2.unified.service.fullpower.domain.repository;

import com.rbac2.unified.service.fullpower.domain.model.Role;
import java.util.List;
import java.util.Optional;

/** 角色聚合的存取端口。 */
public interface RoleRepository {

  /** 按标识加载。 */
  Optional<Role> findById(Long id);

  /** 按全局唯一名称查询角色，包含停用角色。 */
  Optional<Role> findByName(String name);

  /** 加载全部聚合。 */
  List<Role> findAll();

  /** 检查直接用户。 */
  boolean hasUsers(Long id);

  /** 检查直属下级。 */
  boolean hasChildren(Long id);

  /** 保存并返回生效的聚合。 */
  Role save(Role value);

  /** 删除当前聚合。 */
  void delete(Role value);
}
