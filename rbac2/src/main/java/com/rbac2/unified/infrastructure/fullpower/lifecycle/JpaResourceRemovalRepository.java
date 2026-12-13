package com.rbac2.unified.infrastructure.fullpower.lifecycle;

import com.rbac2.unified.infrastructure.persistence.entity.UserAccount;
import com.rbac2.unified.infrastructure.persistence.mapper.ApiMapper;
import com.rbac2.unified.infrastructure.persistence.mapper.ApiPermissionMapper;
import com.rbac2.unified.infrastructure.persistence.mapper.ApplicationMapper;
import com.rbac2.unified.infrastructure.persistence.mapper.PermissionMapper;
import com.rbac2.unified.infrastructure.persistence.mapper.ResourceReferenceMapper;
import com.rbac2.unified.infrastructure.persistence.mapper.SessionMapper;
import com.rbac2.unified.infrastructure.persistence.mapper.UserMapper;
import com.rbac2.unified.infrastructure.security.DataProtection;
import com.rbac2.unified.service.fullpower.domain.model.ResourceRemoval.App;
import com.rbac2.unified.service.fullpower.domain.model.ResourceRemoval.Permission;
import com.rbac2.unified.service.fullpower.domain.model.ResourceRemoval.User;
import com.rbac2.unified.service.fullpower.domain.repository.ResourceRemovalRepository;
import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.util.Comparator;
import java.util.List;
import java.util.Optional;
import lombok.RequiredArgsConstructor;
import org.springframework.context.annotation.Profile;
import org.springframework.stereotype.Repository;

/** 复用现有资源实体、引用查询和会话撤销。 */
@Repository
@Profile("fullpower")
@RequiredArgsConstructor
public class JpaResourceRemovalRepository implements ResourceRemovalRepository {
  private final UserMapper users;
  private final SessionMapper sessions;
  private final ApplicationMapper applications;
  private final PermissionMapper permissions;
  private final ApiMapper apis;
  private final ApiPermissionMapper links;
  private final ResourceReferenceMapper references;
  private final DataProtection protection;

  /** 锁定用户并生成可审计的快照。 */
  @Override
  public Optional<User> lockUser(long id) {
    return users.findOrganizationUsersForUpdate(List.of(id)).stream().findFirst()
        .map(user -> new User(user.getId(), protection.name(user), user.getDepartmentId()));
  }

  /** 检查停止服务前需解除的业务引用。 */
  @Override
  public boolean userReferenced(long id) {
    return references.userReferenced(id);
  }

  /** 保留历史记录所需的用户标识，立即注销会话。 */
  @Override
  public void removeUser(long id) {
    UserAccount user = users.findById(id).orElseThrow();
    user.setDeletedAt(LocalDateTime.now(ZoneOffset.UTC).withNano(0));
    user.setStatus(UserAccount.DISABLED);
    protection.signProfile(user);
    sessions.revokeAllForUser(id);
  }

  /** 按 ID 读取接入应用。 */
  @Override
  public Optional<App> findApp(long id) {
    return applications.findById(id).map(row -> new App(row.getId(), row.getCode(), row.getName()));
  }

  /** 加载应用的菜单、按钮和登录权限。 */
  @Override
  public List<Permission> permissions(long app) {
    return permissions.findByApplicationIdOrderByIdAsc(app).stream().map(row ->
        new Permission(row.getId(), row.getName(), row.getType(), row.getParentId())).toList();
  }

  /** 保留授权、约束及历史申请的引用完整性。 */
  @Override
  public boolean permissionsReferenced(List<Long> ids) {
    return references.permissionsReferenced(ids);
  }

  /** 先解除接口关联并删除子权限，再清理应用。 */
  @Override
  public void removeApp(long id, List<Permission> catalog) {
    links.deleteAll(links.findByPermissionIdIn(catalog.stream().map(Permission::id).toList()));
    catalog.stream().sorted(Comparator.comparing(permission -> permission.parentId() == null))
        .forEach(permission -> permissions.deleteById(permission.id()));
    apis.deleteAll(apis.findByApplicationId(id));
    references.removeRoleCodes(id);
    applications.deleteById(id);
  }

  /** 解除权限接口关联，然后删除目录项。 */
  @Override
  public void removePermission(long id) {
    links.deleteAll(links.findByPermissionId(id));
    permissions.deleteById(id);
  }
}
