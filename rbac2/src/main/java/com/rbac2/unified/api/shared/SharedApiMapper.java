package com.rbac2.unified.api.shared;

import com.rbac2.unified.api.shared.vo.ApiCheckVO;
import com.rbac2.unified.api.shared.vo.PageVO;
import com.rbac2.unified.api.shared.vo.PermissionCheckVO;
import com.rbac2.unified.api.shared.vo.RoleRefVO;
import com.rbac2.unified.service.port.shared.result.ApiCheckResult;
import com.rbac2.unified.service.port.shared.result.PageResult;
import com.rbac2.unified.service.port.shared.result.PermissionCheckResult;
import com.rbac2.unified.service.port.shared.result.RoleRefResult;
import java.util.function.Function;

/** 在 HTTP 接口模型与共用业务契约之间转换。 */
public final class SharedApiMapper {

  private SharedApiMapper() {}

  /** 将ApiCheck用例结果转换为 HTTP 响应。 */
  public static ApiCheckVO toVO(ApiCheckResult result) {
    if (result == null) {
      return null;
    }
    return new ApiCheckVO(
        result.operationId(),
        result.allowed());
  }

  /** 将PermissionCheck用例结果转换为 HTTP 响应。 */
  public static PermissionCheckVO toVO(PermissionCheckResult result) {
    if (result == null) {
      return null;
    }
    return new PermissionCheckVO(
        result.allowed());
  }

  /** 按指定的映射转换分页内容，保留原分页信息。 */
  public static <R, V> PageVO<V> toVO(PageResult<R> result, Function<R, V> mapper) {
    return new PageVO<>(result.items().stream().map(mapper).toList(),
        result.page(), result.pageSize(), result.total());
  }

  /** 将多个业务模块使用的角色引用映射为统一响应。 */
  public static RoleRefVO toVO(RoleRefResult result) {
    return new RoleRefVO(result.id(), result.name());
  }
}
