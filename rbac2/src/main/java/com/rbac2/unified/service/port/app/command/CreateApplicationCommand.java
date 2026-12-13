package com.rbac2.unified.service.port.app.command;

import lombok.AllArgsConstructor;
import lombok.Getter;

/** 登记应用的业务命令。 */
@Getter
@AllArgsConstructor
public final class CreateApplicationCommand {
  private String name;
  private String code;
}
