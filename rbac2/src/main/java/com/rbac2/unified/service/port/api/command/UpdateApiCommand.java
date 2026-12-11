package com.rbac2.unified.service.port.api.command;

import lombok.AllArgsConstructor;
import lombok.Getter;

/**
 * 修改接口的业务命令：只修改提交的字段。
 *
 * <p>显式传 null 视为请求不合法。
 */
@Getter
@AllArgsConstructor
public final class UpdateApiCommand {
  private String operationId;
  private String httpMethod;
  private String path;
}
