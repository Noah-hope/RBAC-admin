package com.rbac2.unified.service.ddd.domain.model;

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

  /** 从持久化状态恢复。 */
  public static BusinessApplication restore(
      Long id,
      String code,
      String name,
      ResourceStatus status) {
    return new BusinessApplication(
        id, code, name, status);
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

  /** 更新启停状态，返回状态是否实际发生变化。 */
  public boolean changeStatus(ResourceStatus status) {
    if (this.status == status) {
      return false;
    }
    this.status = status;
    return true;
  }
}
