package com.rbac2.unified.service.fullpower.domain.model;

import com.rbac2.unified.service.fullpower.domain.collaboration.PermissionDependencies;
import com.rbac2.unified.service.port.common.ResourceStatus;
import com.rbac2.unified.service.port.constraint.TargetType;
import com.rbac2.unified.service.port.error.BusinessException;
import com.rbac2.unified.service.port.permission.PermissionType;
import lombok.AccessLevel;
import lombok.AllArgsConstructor;
import lombok.Getter;

/** 权限聚合根。 */
@Getter
@AllArgsConstructor(access = AccessLevel.PRIVATE)
public final class Permission {
  private final Long id;
  private final Long applicationId;
  private Long parentId;
  private String name;
  private String code;
  private PermissionType type;
  private ResourceStatus status;

  @Getter(AccessLevel.NONE)
  private transient PermissionDependencies dependencies;

  /** 由目录注入本次调用使用的协作者。 */
  public Permission attach(PermissionDependencies dependencies) {
    this.dependencies = dependencies;
    return this;
  }

  /** 从持久化状态恢复。 */
  public static Permission restore(
      Long id,
      Long applicationId,
      Long parentId,
      String name,
      String code,
      PermissionType type,
      ResourceStatus status) {
    return new Permission(
        id, applicationId, parentId, name, code, type, status, null);
  }

  /** 建立菜单或按钮。 */
  public static Permission create(Long applicationId, String name, String code, PermissionType type, Permission menu) {
    Permission permission = restore(null, applicationId, null, name, code, type, ResourceStatus.ACTIVE);
    permission.changeMenu(menu);
    return permission;
  }

  /** 修改权限信息，已挂按钮的菜单不能变为按钮。 */
  public void updateBasicInfo(String name, String code, PermissionType type, boolean hasButtons) {
    if (type == PermissionType.BUTTON && hasButtons) {
      throw BusinessException.conflict("请先移除下级按钮");
    }
    this.name = name;
    this.code = code;
    this.type = type;
    if (isMenu()) {
      parentId = null;
    }
  }

  /** 判断菜单类型。 */
  public boolean isMenu() {
    return type == PermissionType.MENU;
  }

  /** 判断按钮类型。 */
  public boolean isButton() {
    return type == PermissionType.BUTTON;
  }

  /** 按钮可独立存在，也可关联同应用下的菜单。 */
  public void changeMenu(Permission menu) {
    if (menu != null && (!isButton() || !menu.isMenu() || !menu.belongsTo(applicationId)
        || menu.id == null || menu.id.equals(id))) {
      throw BusinessException.invalidInput("所属菜单必须是同应用的其他菜单权限");
    }
    parentId = menu == null ? null : menu.id;
  }

  /** 检查所有外部引用。 */
  public void requireDeletable(boolean assigned, boolean linked, boolean referenced, boolean hasButtons) {
    if (assigned || linked || referenced || hasButtons) {
      throw BusinessException.conflict("权限仍有角色、接口、约束或下级按钮关联");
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

  /** 校验所属应用。 */
  public boolean belongsTo(Long appId) {
    return applicationId.equals(appId);
  }

  /** 保存最终状态，重新装配持久化后的聚合。 */
  public Permission save() {
    return dependencies.permissions().save(this).attach(dependencies);
  }

  /** 解除引用后删除。 */
  public void delete() {
    requireDeletable(dependencies.permissions().hasRoles(id), dependencies.permissions().hasApis(id),
        dependencies.rules().references(TargetType.RP, id), dependencies.permissions().hasButtons(id));
    dependencies.permissions().delete(this);
  }
}
