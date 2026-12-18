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

  /** 同时修改基本信息和菜单归属，按最终配置校验后再变更。 */
  public void update(String name, String code, PermissionType type, Permission menu, boolean hasButtons) {
    applyConfiguration(name, code, type, resolveMenuId(type, menu), hasButtons);
  }

  /** 单独修改基本信息，转为菜单时清除原有归属。 */
  public void updateBasicInfo(String name, String code, PermissionType type, boolean hasButtons) {
    applyConfiguration(name, code, type, type == PermissionType.MENU ? null : parentId, hasButtons);
  }

  /** 已挂按钮的菜单不能变为按钮。 */
  private void applyConfiguration(String name, String code, PermissionType type, Long parentId, boolean hasButtons) {
    if (type == PermissionType.BUTTON && hasButtons) {
      throw BusinessException.conflict("请先移除下级按钮");
    }
    requireValidLoginPermission(code, type, parentId);
    this.name = name;
    this.code = code;
    this.type = type;
    this.parentId = parentId;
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
    Long newParentId = resolveMenuId(type, menu);
    requireValidLoginPermission(code, type, newParentId);
    parentId = newParentId;
  }

  /** 所属菜单须已登记在当前应用中，且只能用于其他按钮。 */
  private Long resolveMenuId(PermissionType type, Permission menu) {
    if (menu == null) {
      return null;
    }
    if (menu.id == null || !menu.belongsTo(applicationId)) {
      throw BusinessException.notFound("权限不存在");
    }
    if (type != PermissionType.BUTTON || !menu.isMenu() || menu.id.equals(id)) {
      throw BusinessException.conflict("按钮只能归属同应用下的菜单");
    }
    return menu.id;
  }

  /** 登录权限不能依赖登录后才可访问的菜单。 */
  private static void requireValidLoginPermission(String code, PermissionType type, Long parentId) {
    if ("application:login".equals(code) && (type != PermissionType.BUTTON || parentId != null)) {
      throw BusinessException.conflict("登录权限须为独立按钮");
    }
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
