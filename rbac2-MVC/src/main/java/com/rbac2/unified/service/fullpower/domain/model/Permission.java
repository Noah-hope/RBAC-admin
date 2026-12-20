package com.rbac2.unified.service.fullpower.domain.model;

import com.rbac2.unified.service.fullpower.domain.collaboration.PermissionDependencies;
import com.rbac2.unified.service.port.common.ResourceStatus;
import com.rbac2.unified.service.port.error.BusinessException;
import com.rbac2.unified.service.port.permission.PermissionType;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import lombok.AccessLevel;
import lombok.AllArgsConstructor;
import lombok.Getter;

/** 权限聚合根。 */
@Getter
@AllArgsConstructor(access = AccessLevel.PRIVATE)
public final class Permission {
  /** 各应用独立配置的登录按钮。 */
  public static final String LOGIN_CODE = "application:login";

  private final Long id;
  private final Long applicationId;
  private Long parentId;
  private String name;
  private String code;
  private PermissionType type;
  private ResourceStatus status;

  @Getter(AccessLevel.NONE)
  private transient PermissionDependencies dependencies;

  /** 装配本次操作需要的仓储与授权能力。 */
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

  /** 创建待配置的权限，装配后由 configureAndSave 按最终菜单归属校验。 */
  public static Permission create(Long applicationId, String name, String code, PermissionType type) {
    return restore(null, applicationId, null, name, code, type, ResourceStatus.ACTIVE);
  }

  /** 已有菜单对象时直接完成归属校验。 */
  public static Permission create(Long applicationId, String name, String code, PermissionType type, Permission menu) {
    Permission permission = create(applicationId, name, code, type);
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
    if (LOGIN_CODE.equals(code) && (type != PermissionType.BUTTON || parentId != null)) {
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

  /** 校验所属应用。 */
  public boolean belongsTo(Long appId) {
    return applicationId.equals(appId);
  }

  /** 按初始资料配置菜单和接口。 */
  public Permission configureAndSave(Long menuId, List<Long> apiIds) {
    requireAvailable(code);
    Long oldMenu = parentId;
    changeMenu(menu(menuId));
    return saveConfiguration(oldMenu, apiIds);
  }

  /** 按修改后的标识、类型和菜单校验最终配置。 */
  public Permission update(String name, String code, PermissionType type, Long menuId, List<Long> apiIds) {
    requireAvailable(code);
    Long oldMenu = parentId;
    update(name, code, type, menu(menuId), dependencies.permissions().hasButtons(id));
    return saveConfiguration(oldMenu, apiIds);
  }

  /** 新增权限没有存量授权，只有已有权限调整菜单时才复核角色权限。 */
  private Permission saveConfiguration(Long oldMenu, List<Long> apiIds) {
    Permission saved = saveWithApis(apiIds);
    if (id != null && !Objects.equals(oldMenu, parentId)) {
      checkRolePermissions();
    }
    return saved;
  }

  /** 同一应用内的权限标识唯一，编辑时允许保留自身标识。 */
  private void requireAvailable(String newCode) {
    if (dependencies.permissions().findByApplicationIdAndCode(applicationId, newCode)
        .filter(other -> !other.getId().equals(id)).isPresent()) {
      throw BusinessException.conflict("应用内权限标识已存在");
    }
  }

  private Permission menu(Long menuId) {
    return menuId == null ? null : dependencies.permissions().findById(menuId)
        .orElseThrow(() -> BusinessException.notFound("权限不存在"));
  }

  /** 先验证全部接口，再保存权限并仅修改变化的关联。 */
  private Permission saveWithApis(List<Long> apiIds) {
    Map<Long, Api> affected = new HashMap<>();
    if (id != null) {
      dependencies.apis().findByPermissionId(id).forEach(api -> affected.put(api.getId(), api));
    }
    Set<Long> desiredApiIds = Set.copyOf(apiIds);
    for (Long apiId : desiredApiIds) {
      affected.computeIfAbsent(apiId, key -> dependencies.apis().findById(key)
          .orElseThrow(() -> BusinessException.notFound("接口不存在")));
    }
    desiredApiIds.forEach(apiId -> affected.get(apiId).requireCanLink(this));

    Permission saved = dependencies.permissions().save(this).attach(dependencies);
    for (Api api : affected.values()) {
      if (api.synchronizePermission(saved, desiredApiIds)) {
        dependencies.apis().save(api);
      }
    }
    return saved;
  }

  /** 仅在启停状态变化时保存权限并校验存量授权。 */
  public Permission changeStatus(ResourceStatus status) {
    if (this.status == status) {
      return this;
    }
    this.status = status;
    Permission saved = dependencies.permissions().save(this).attach(dependencies);
    checkRolePermissions();
    return saved;
  }

  private void checkRolePermissions() {
    PermissionCatalog catalog = dependencies.permissionCatalogGateway().loadAll();
    dependencies.constraints().requireValidRolePermissions(
        dependencies.rules().findAll(), dependencies.roles().findAll(), catalog);
  }

  /** 只有解除所有引用才能删除。 */
  public void delete() {
    requireDeletable(dependencies.usageGateway().hasRoles(id), dependencies.usageGateway().hasApis(id),
        dependencies.usageGateway().isReferencedByRule(id), dependencies.permissions().hasButtons(id));
    dependencies.permissions().delete(this);
  }
}
