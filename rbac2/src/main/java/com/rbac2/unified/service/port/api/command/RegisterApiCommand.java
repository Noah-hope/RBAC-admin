package com.rbac2.unified.service.port.api.command;

import lombok.AllArgsConstructor;
import lombok.Getter;

/** 登记接口的业务命令；三个字段与 {@link Api} 同名。 */
@Getter
@AllArgsConstructor
public final class RegisterApiCommand {
  private String operationId;
  private String httpMethod;
  private String path;
}
