package com.rbac2.unified.api.user.dto;

import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import java.util.List;
import org.hibernate.validator.constraints.UniqueElements;

/** 替换直接角色。 */
public record RoleAssignmentDTO(
    @NotNull(message = "必须提供角色 ID 列表")
    @UniqueElements(message = "角色 ID 不能重复")
    List<@NotNull(message = "角色 ID 不能为空") @Positive(message = "角色 ID 必须大于 0") Long> roleIds) {
}
