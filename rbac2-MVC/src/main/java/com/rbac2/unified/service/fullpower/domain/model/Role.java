package com.rbac2.unified.service.fullpower.domain.model;

import com.rbac2.unified.service.fullpower.domain.collaboration.RoleDependencies;
import com.rbac2.unified.service.port.common.ResourceStatus;
import com.rbac2.unified.service.port.constraint.TargetType;
import com.rbac2.unified.service.port.error.BusinessException;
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

  /** 由目录注入本次调用使用的协作者。 */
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

  /** 更新启停状态。 */
  public void changeStatus(ResourceStatus status) {
    this.status = status;
  }

  /** 保存前检查名称是否被其他角色占用，停用角色仍占用名称。 */
  public Role save() {
    if (dependencies.roles().findByName(name).filter(existing -> !existing.getId().equals(id)).isPresent()) {
      throw BusinessException.conflict("角色名称已存在");
    }
    return dependencies.roles().save(this).attach(dependencies);
  }

  /** 解除引用后删除。 */
  public void delete() {
    requireDeletable(dependencies.roles().hasUsers(id), dependencies.roles().hasChildren(id),
        dependencies.rules().references(TargetType.UR, id));
    dependencies.roles().delete(this);
  }
}
