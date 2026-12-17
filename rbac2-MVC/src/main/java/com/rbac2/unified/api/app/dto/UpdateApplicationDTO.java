package com.rbac2.unified.api.app.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

/** 修改应用名称。 */
public record UpdateApplicationDTO(
    @NotBlank(message = "应用名称不能为空")
    @Size(max = 64, message = "应用名称不能超过 {max} 个字符")
    String name) {
}
