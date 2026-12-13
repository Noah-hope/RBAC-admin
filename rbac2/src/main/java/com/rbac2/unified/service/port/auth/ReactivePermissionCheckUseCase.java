package com.rbac2.unified.service.port.auth;

import com.rbac2.unified.service.port.auth.query.SessionAccessQuery;
import com.rbac2.unified.service.port.auth.result.CurrentUserResult;
import com.rbac2.unified.service.port.shared.result.ApiCheckResult;
import com.rbac2.unified.service.port.shared.result.PermissionCheckResult;
import reactor.core.publisher.Mono;

/** 定义高频身份与权限查询的响应式契约。 */
public interface ReactivePermissionCheckUseCase {
  /**
   * 查询当前用户在目标应用中的身份、角色与有效权限。
   *
   * @param query 已验签的令牌信息及目标应用
   * @return 当前用户及其应用授权
   */
  Mono<CurrentUserResult> current(SessionAccessQuery query);

  /**
   * 检查用户是否拥有目标应用的前端权限。
   *
   * @param query 已验签的令牌信息及目标应用
   * @param permission 权限编码
   * @return 权限检查结果
   */
  Mono<PermissionCheckResult> permission(SessionAccessQuery query, String permission);

  /**
   * 检查用户是否可以调用目标应用中已登记的接口。
   *
   * @param query 已验签的令牌信息及目标应用
   * @param operation 接口标识
   * @return 接口授权结果
   */
  Mono<ApiCheckResult> api(SessionAccessQuery query, String operation);
}
