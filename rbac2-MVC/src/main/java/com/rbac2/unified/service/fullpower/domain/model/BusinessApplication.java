package com.rbac2.unified.service.fullpower.domain.model;

import com.rbac2.unified.service.fullpower.domain.collaboration.BusinessApplicationDependencies;
import com.rbac2.unified.service.port.common.ResourceStatus;
import com.rbac2.unified.service.port.error.BusinessException;
import lombok.AccessLevel;
import lombok.AllArgsConstructor;
import lombok.Getter;

/** 接入应用聚合根。 */
@Getter
@AllArgsConstructor(access = AccessLevel.PRIVATE)
public final class BusinessApplication {
  private final Long id;
  private final String code;
  private String name;
  private ResourceStatus status;

  @Getter(AccessLevel.NONE)
  private transient BusinessApplicationDependencies dependencies;

  /** 装配本次操作需要的仓储与授权能力。 */
  public BusinessApplication attach(BusinessApplicationDependencies dependencies) {
    this.dependencies = dependencies;
    return this;
  }

  /** 从持久化状态恢复。 */
  public static BusinessApplication restore(
      Long id,
      String code,
      String name,
      ResourceStatus status) {
    return new BusinessApplication(
        id, code, name, status, null);
  }

  /** 登记应用，应用编码保持不变。 */
  public static BusinessApplication register(String code, String name) {
    return restore(null, code, name, ResourceStatus.ACTIVE);
  }

  /** 修改应用名称。 */
  public void rename(String name) {
    this.name = name;
  }

  /** 应用下仍有资源时不能删除。 */
  public void requireDeletable(boolean hasPermissions, boolean hasApis) {
    if (hasPermissions || hasApis) {
      throw BusinessException.conflict("请先删除应用下的权限和接口");
    }
  }

  /** 判断是否启用。 */
  public boolean isActive() {
    return status == ResourceStatus.ACTIVE;
  }

  /** 保存应用名称，接入编码不变。 */
  public BusinessApplication update(String name) {
    rename(name);
    return save();
  }

  /** 仅在启停状态变化时保存应用并校验角色权限。 */
  public BusinessApplication changeStatus(ResourceStatus status) {
    if (this.status == status) {
      return this;
    }
    this.status = status;
    BusinessApplication saved = save();
    PermissionCatalog catalog = dependencies.permissionCatalogGateway().loadAll();
    dependencies.constraints().requireValidRolePermissions(
        dependencies.rules().findAll(), dependencies.roles().findAll(), catalog);
    return saved;
  }

  /** 应用编码创建后不可修改，仅在首次保存时检查唯一性。 */
  public BusinessApplication save() {
    if (id == null && dependencies.applications().findByCode(code).isPresent()) {
      throw BusinessException.conflict("应用编码已存在");
    }
    return dependencies.applications().save(this).attach(dependencies);
  }

  /** 删除无权限和接口的应用并注销其会话。 */
  public void delete() {
    requireDeletable(dependencies.usageGateway().hasPermissions(id), dependencies.usageGateway().hasApis(id));
    dependencies.sessions().deleteByApplicationId(id);
    dependencies.applications().delete(this);
  }
}
