package com.rbac2.unified.api.department.dto;

import com.fasterxml.jackson.annotation.JsonProperty;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;

/** 设置部门名称和上级。 */
public record ConfigureDepartmentDTO(
    @Size(min = 1, max = 24, message = "部门名称长度须为 {min} 至 {max} 个字符")
    @NotBlank(message = "部门名称不能为空")
    String name,
    @JsonProperty(required = true)
    @Positive(message = "上级 ID 必须大于 0")
    Long parentId) {
}
