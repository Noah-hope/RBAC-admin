package com.rbac2.unified.service.ddd.domain.model;

import com.rbac2.unified.service.port.common.ResourceStatus;
import com.rbac2.unified.service.port.error.BusinessException;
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

  /** 从持久化状态恢复。 */
  public static Role restore(
      Long id,
      String name,
      String description,
      ResourceStatus status,
      Set<Long> parentIds,
      Set<Long> permissionIds) {
    return new Role(
        id, name, description, status, Set.copyOf(parentIds), Set.copyOf(permissionIds));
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

  /** 更新启停状态，返回状态是否发生变化。 */
  public boolean changeStatus(ResourceStatus status) {
    if (this.status == status) {
      return false;
    }
    this.status = status;
    return true;
  }
}
