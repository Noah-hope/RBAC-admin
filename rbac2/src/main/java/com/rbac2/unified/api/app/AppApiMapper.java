package com.rbac2.unified.api.app;

import com.rbac2.unified.api.app.dto.ApplicationCreateDTO;
import com.rbac2.unified.api.app.dto.ApplicationRenameDTO;
import com.rbac2.unified.api.app.vo.ApplicationPermissionsVO;
import com.rbac2.unified.api.app.vo.ApplicationVO;
import com.rbac2.unified.api.permission.PermissionApiMapper;
import com.rbac2.unified.service.port.app.command.CreateApplicationCommand;
import com.rbac2.unified.service.port.app.command.UpdateApplicationCommand;
import com.rbac2.unified.service.port.app.result.ApplicationPermissionsResult;
import com.rbac2.unified.service.port.app.result.ApplicationResult;
import java.util.List;
import java.util.function.Function;

/** 在 HTTP 接口模型与共用业务契约之间转换。 */
public final class AppApiMapper {

  private AppApiMapper() {}

  /** 将已校验的请求转换为CreateApplication用例命令。 */
  public static CreateApplicationCommand toCommand(ApplicationCreateDTO request) {
    return new CreateApplicationCommand(
        request.getName(),
        request.getCode());
  }

  /** 将已校验的请求转换为UpdateApplication用例命令。 */
  public static UpdateApplicationCommand toCommand(ApplicationRenameDTO request) {
    return new UpdateApplicationCommand(
        request.name(),
        request.status());
  }

  /** 将ApplicationPermissions用例结果转换为 HTTP 响应。 */
  public static ApplicationPermissionsVO toVO(ApplicationPermissionsResult result) {
    if (result == null) {
      return null;
    }
    return new ApplicationPermissionsVO(
        result.applicationId(),
        result.applicationName(),
        mapList(result.menus(), item -> PermissionApiMapper.toVO(item)),
        result.status(),
        PermissionApiMapper.toVO(result.loginPermission()));
  }

  /** 将Application用例结果转换为 HTTP 响应。 */
  public static ApplicationVO toVO(ApplicationResult result) {
    if (result == null) {
      return null;
    }
    return new ApplicationVO(
        result.id(),
        result.name(),
        result.code(),
        result.status());
  }


  /** 映射列表中的对象并保留未提供的可选列表。 */
  private static <R, V> List<V> mapList(List<R> items, Function<R, V> mapper) {
    return items == null ? null : items.stream().map(mapper).toList();
  }

}
