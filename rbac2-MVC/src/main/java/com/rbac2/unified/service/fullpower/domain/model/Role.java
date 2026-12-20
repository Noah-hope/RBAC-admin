package com.rbac2.unified.service.fullpower.domain.model;

import com.rbac2.unified.service.fullpower.domain.collaboration.RoleDependencies;
import com.rbac2.unified.service.port.common.ResourceStatus;
import com.rbac2.unified.service.port.constraint.TargetType;
import com.rbac2.unified.service.port.error.BusinessException;
import java.util.List;
import java.util.Locale;
import java.util.Objects;
import java.util.Set;
import lombok.AccessLevel;
import lombok.AllArgsConstructor;
import lombok.Getter;

/** 角色聚合根。 */
@Getter
@AllArgsConstructor(access = AccessLevel.PRIVATE)
public final class Role {
  private final Long id;
  private String name;
  private String description;
  private ResourceStatus status;
  private Set<Long> parentIds;
  private Set<Long> permissionIds;

  @Getter(AccessLevel.NONE)
  private transient RoleDependencies dependencies;

  /** 装配本次操作需要的仓储与授权能力。 */
  public Role attach(RoleDependencies dependencies) {
    this.dependencies = dependencies;
    return this;
  }

  /** 从持久化状态恢复。 */
  public static Role restore(
      Long id,
      String name,
      String description,
      ResourceStatus status,
      Set<Long> parentIds,
      Set<Long> permissionIds) {
    return new Role(
        id, name, description, status, Set.copyOf(parentIds), Set.copyOf(permissionIds), null);
  }

  /** 创建未配置的角色。 */
  public static Role create(String name, String description) {
    return restore(null, name.strip(), description, ResourceStatus.ACTIVE, Set.of(), Set.of());
  }

  /** 按状态筛选，关键字忽略大小写匹配角色名称或描述。 */
  public boolean matchesQuery(ResourceStatus requestedStatus, String keyword) {
    if (requestedStatus != null && status != requestedStatus) {
      return false;
    }
    if (keyword == null || keyword.isEmpty()) {
      return true;
    }
    String normalized = keyword.toLowerCase(Locale.ROOT);
    return name.toLowerCase(Locale.ROOT).contains(normalized)
        || Objects.toString(description, "").toLowerCase(Locale.ROOT).contains(normalized);
  }

  /** 更新名称与说明。 */
  public void updateBasicInfo(String name, String description) {
    this.name = name.strip();
    this.description = description;
  }

  /** 配置直接权限，菜单完整性按变更后的整棵继承图校验。 */
  public void configurePermissions(Set<Long> ids, PermissionCatalog catalog) {
    catalog.ensureAllExist(ids);
    permissionIds = Set.copyOf(ids);
  }

  /** 配置直属父角色。 */
  public void configureParents(Set<Long> ids, RoleHierarchy hierarchy) {
    hierarchy.validateInheritance(id, ids);
    parentIds = Set.copyOf(ids);
  }

  /** 检查用户、继承边及约束引用。 */
  public void requireDeletable(boolean assigned, boolean hasChildren, boolean referenced) {
    if (assigned || hasChildren || !parentIds.isEmpty() || referenced) {
      throw BusinessException.conflict("请先解除角色分配、继承及约束引用");
    }
  }

  /** 判断是否启用。 */
  public boolean isActive() {
    return status == ResourceStatus.ACTIVE;
  }

  /** 编辑时按最终的继承关系检查按钮归属。 */
  public Role update(String name, String description, Set<Long> parents, Set<Long> permissions) {
    updateBasicInfo(name, description);
    return configureAndSave(parents, permissions);
  }

  /** 新增和编辑均按完整配置检查名称、继承与直接授权，再保存并校验约束。 */
  public Role configureAndSave(Set<Long> parents, Set<Long> permissions) {
    if (dependencies.roles().findByName(name).filter(existing -> !existing.getId().equals(id)).isPresent()) {
      throw BusinessException.conflict("角色名称已存在");
    }
    configureParents(parents, new RoleHierarchy(dependencies.roles().findAll()));
    PermissionCatalog catalog = dependencies.permissionCatalogGateway().loadAll();
    configurePermissions(permissions, catalog);
    return saveAndValidate(catalog);
  }

  /** 仅在状态变化时保存角色并校验授权约束。 */
  public Role changeStatus(ResourceStatus status) {
    if (this.status == status) {
      return this;
    }
    this.status = status;
    return saveAndValidate(dependencies.permissionCatalogGateway().loadAll());
  }

  /** 使用写入后的完整角色图校验两种关系，违规由外层事务回滚。 */
  private Role saveAndValidate(PermissionCatalog catalog) {
    Role saved = dependencies.roles().save(this).attach(dependencies);
    List<AuthorizationRule> rules = dependencies.rules().findAll();
    boolean checkUsers = rules.stream().anyMatch(rule -> rule.appliesTo(TargetType.UR));
    List<User> users = checkUsers ? dependencies.users().findAll() : List.of();
    dependencies.constraints().requireValid(rules, users, dependencies.roles().findAll(), catalog);
    return saved;
  }

  /** 检查持有人、继承和规则引用，再删除当前角色。 */
  public void delete() {
    requireDeletable(dependencies.usageGateway().hasUsers(id), dependencies.roles().hasChildren(id),
        dependencies.usageGateway().isReferencedByRule(id));
    dependencies.roles().delete(this);
  }
}
