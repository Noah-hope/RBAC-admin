package com.rbac2.unified.service.fullpower.domain.repository;

import com.rbac2.unified.service.fullpower.domain.model.ResourceRemoval.App;
import com.rbac2.unified.service.fullpower.domain.model.ResourceRemoval.Permission;
import com.rbac2.unified.service.fullpower.domain.model.ResourceRemoval.User;
import java.util.List;
import java.util.Optional;

/** 资源退出和引用检查端口。 */
public interface ResourceRemovalRepository {

  /** 加锁读取尚在组织内的用户。 */
  Optional<User> lockUser(long id);

  /** 检查是否仍有角色或待审核申请。 */
  boolean userReferenced(long id);

  /** 标记用户退出组织并撤销会话。 */
  void removeUser(long id);

  /** 查找应用。 */
  Optional<App> findApp(long id);

  /** 查找应用目录。 */
  List<Permission> permissions(long app);

  /** 检查权限的授权、规则和申请引用。 */
  boolean permissionsReferenced(List<Long> ids);

  /** 清理应用目录及登记。 */
  void removeApp(long id, List<Permission> permissions);

  /** 清理权限和它的 API 关联。 */
  void removePermission(long id);
}
