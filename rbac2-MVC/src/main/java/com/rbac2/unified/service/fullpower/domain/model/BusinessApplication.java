package com.rbac2.unified.service.fullpower.domain.model;

import com.rbac2.unified.service.fullpower.domain.collaboration.BusinessApplicationDependencies;
import com.rbac2.unified.service.port.common.ResourceStatus;
import com.rbac2.unified.service.port.error.BusinessException;
import com.rbac2.unified.service.port.permission.PermissionType;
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

  /** 由目录注入本次调用使用的协作者。 */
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

  /** 更新启停状态。 */
  public void changeStatus(ResourceStatus status) {
    this.status = status;
  }

  /** 保存最终状态，重新装配持久化后的聚合。 */
  public BusinessApplication save() {
    BusinessApplication saved = dependencies.applications().save(this).attach(dependencies);
    if (id == null) {
      dependencies.permissions().save(Permission.create(saved.id, "登录应用", "application:login",
          PermissionType.BUTTON, null));
    }
    return saved;
  }

  /** 解除引用后删除。 */
  public void delete() {
    requireDeletable(dependencies.applications().hasPermissions(id), dependencies.applications().hasApis(id));
    dependencies.applications().delete(this);
  }
}
