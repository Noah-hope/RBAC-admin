package com.rbac2.unified.service.fullpower.domain.repository;

import com.rbac2.unified.service.fullpower.domain.model.User;
import com.rbac2.unified.service.fullpower.domain.model.User.Assignment;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;

/** FullPower 用户领域仓储端口，直接存取 {@link User} 领域对象。 */
public interface ManagedUserRepository {

  /** 按登录名查找未删除用户并校验资料与直接角色完整性。 */
  Optional<User> findByUsername(String username);

  /** 按部门集合读取组织用户列表。 */
  List<User> inDepartments(Set<Long> departmentIds);

  /** 按 ID 查找未删除组织用户。 */
  Optional<User> find(long id);

  /** 按 ID 加行锁读取未删除组织用户。 */
  Optional<User> lock(long id);

  /** 批量读取用户的直属角色名称与类型。 */
  Map<Long, List<Assignment>> assignments(List<Long> userIds);

  /** 查询预置部门管理员角色 ID。 */
  long departmentAdminRoleId();

  /** 保存新用户并返回数据库生成的 ID。 */
  long create(User user);

  /** 更新已有用户的资料、所属部门、状态和密码摘要。 */
  void save(User user);

  /** 替换已验证的旧密码摘要，同时更新账号资料签名。 */
  void upgradePassword(long userId, String digest);

  /** 授予或撤销预置部门管理员角色并重新签名。 */
  void setDepartmentAdministrator(long id, boolean enabled);

  /** 停用账号后撤销该用户的全部服务端会话。 */
  void revokeSessions(long id);
}
