package com.rbac2.unified.api.shared.dto;

import com.rbac2.unified.service.port.common.ResourceStatus;
import jakarta.validation.constraints.NotNull;

/** 用户、角色、应用、权限和约束共用的启停请求。 */
public record StatusChangeDTO(
    @NotNull(message = "状态不能为空")
    ResourceStatus status) {
}
