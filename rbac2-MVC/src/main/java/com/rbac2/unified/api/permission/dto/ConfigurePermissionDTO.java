package com.rbac2.unified.api.permission.dto;

import com.fasterxml.jackson.annotation.JsonProperty;
import com.rbac2.unified.api.shared.request.IdentifierPatterns;
import com.rbac2.unified.service.port.permission.PermissionType;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;
import java.util.List;
import org.hibernate.validator.constraints.UniqueElements;

/** 配置权限及关联接口。 */
public record ConfigurePermissionDTO(
    @Size(min = 1, max = 24, message = "权限名称长度须为 {min} 至 {max} 个字符")
    @NotBlank(message = "权限名称不能为空")
    String name,
    @NotNull(message = "权限标识不能为空")
    @Size(min = 1, max = 96, message = "权限标识长度须为 {min} 至 {max} 个字符")
    @Pattern(regexp = IdentifierPatterns.PATH_IDENTIFIER, message = "权限标识格式不正确")
    String code,
    @NotNull(message = "权限类型不能为空")
    PermissionType type,
    @JsonProperty(required = true)
    @Positive(message = "上级 ID 必须大于 0")
    Long parentId,
    @NotNull(message = "必须提供接口 ID 列表")
    @UniqueElements(message = "接口 ID 不能重复")
    List<@NotNull(message = "接口 ID 不能为空") @Positive(message = "接口 ID 必须大于 0") Long> apiIds) {
}
