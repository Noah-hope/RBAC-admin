package com.rbac2.unified.api.app.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;

/** 登记接入应用。 */
public record CreateApplicationDTO(
    @NotBlank(message = "应用名称不能为空")
    @Size(max = 64, message = "应用名称不能超过 {max} 个字符")
    String name,
    @NotNull(message = "应用编码不能为空")
    @Size(max = 64, message = "应用编码不能超过 {max} 个字符")
    @Pattern(regexp = "^[a-z][a-z0-9-]*$", message = "应用编码格式不正确")
    String code) {
}
