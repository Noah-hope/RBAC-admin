package com.rbac2.unified.service.port.auth.query;

import java.util.List;

/**
 * 基于已验签令牌执行会话及应用权限查询所需的信息。
 *
 * @param token 令牌原文，用于核对服务端会话
 * @param subject 令牌主体
 * @param audiences 令牌适用的应用编码
 * @param applicationCode 请求指定的应用编码，可为空
 */
public record SessionAccessQuery(String token, String subject, List<String> audiences, String applicationCode) {
  /** 诊断输出只包含令牌主体和目标应用。 */
  @Override
  public String toString() {
    return "SessionAccessQuery[subject=" + subject + ", applicationCode=" + applicationCode + "]";
  }
}
