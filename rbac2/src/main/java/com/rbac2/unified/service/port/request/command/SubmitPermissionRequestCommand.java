package com.rbac2.unified.service.port.request.command;

import lombok.AllArgsConstructor;
import lombok.Getter;

/** 提交权限申请的业务命令；权限 ID 由 CloneFactory 拷贝到 {@link PermissionRequest}，申请理由去除首尾空白后单独赋值。 */
@Getter
@AllArgsConstructor
public final class SubmitPermissionRequestCommand {
  private Long permissionId;
  private String reason;
}
