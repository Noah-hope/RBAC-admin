package com.rbac2.unified.service.port.auth.result;

import com.rbac2.unified.service.port.shared.result.PageResult;

/**
 * 当前用户的应用访问预览。
 *
 * @param applicationCode 目标应用编码
 * @param loginAllowed 当前是否拥有该应用的登录权
 * @param apiOptions 可供检查的 API，指定接口时为空
 * @param operationId 被检查的接口标识，查询可选接口时为空
 * @param apiAllowed 当前是否可调用指定接口，查询可选接口时为空
 */
public record ApplicationAccessResult(
    String applicationCode, boolean loginAllowed, PageResult<ApiOption> apiOptions,
    String operationId, Boolean apiAllowed) {

  /**
   * 目标应用中已登记的接口选项。
   *
   * @param operationId 接口标识
   * @param httpMethod HTTP 方法
   */
  public record ApiOption(String operationId, String httpMethod) {}
}
