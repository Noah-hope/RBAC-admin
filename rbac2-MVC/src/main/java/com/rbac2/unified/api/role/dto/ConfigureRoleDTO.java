package com.rbac2.unified.api.role.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;
import java.util.List;
import org.hibernate.validator.constraints.UniqueElements;

/** 配置角色及直接授权。 */
public record ConfigureRoleDTO(
    @Size(min = 1, max = 24, message = "角色名称长度须为 {min} 至 {max} 个字符")
    @NotBlank(message = "角色名称不能为空")
    String name,
    @NotNull(message = "角色描述不能为空")
    @Size(max = 48, message = "角色描述不能超过 {max} 个字符")
    String description,
    @NotNull(message = "必须提供父角色 ID 列表")
    @UniqueElements(message = "父角色 ID 不能重复")
    List<@NotNull(message = "父角色 ID 不能为空") @Positive(message = "父角色 ID 必须大于 0") Long> parentRoleIds,
    @NotNull(message = "必须提供权限 ID 列表")
    @UniqueElements(message = "权限 ID 不能重复")
    List<@NotNull(message = "权限 ID 不能为空") @Positive(message = "权限 ID 必须大于 0") Long> permissionIds) {
}
