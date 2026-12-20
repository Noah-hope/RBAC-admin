package com.rbac2.unified.service.fullpower.domain.repository;

import com.rbac2.unified.service.fullpower.domain.model.User;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.Set;

/** 用户聚合的存取端口。 */
public interface UserRepository {

  /** 按标识加载。 */
  Optional<User> findById(Long id);

  /** 返回指定用户中仍存在的 ID，包含停用账号。 */
  Set<Long> findExistingIds(Collection<Long> userIds);

  /** 加载全部聚合。 */
  List<User> findAll();

  /** 按用户 ID 升序加载指定部门的直属用户，包含哪些下级部门由调用方决定。 */
  List<User> findByDepartmentIds(Collection<Long> departmentIds);

  /** 按账号加载。 */
  Optional<User> findByUsername(String username);

  /** 保存并返回生效的聚合。 */
  User save(User value);

  /** 删除当前聚合。 */
  void delete(User value);
}
