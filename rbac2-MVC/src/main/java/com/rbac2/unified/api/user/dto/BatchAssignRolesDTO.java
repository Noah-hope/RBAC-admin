package com.rbac2.unified.api.user.dto;

import com.rbac2.unified.service.port.user.AssignmentAction;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;
import java.util.List;
import org.hibernate.validator.constraints.UniqueElements;

/** 批量授予或撤销角色。 */
public record BatchAssignRolesDTO(
    @NotNull(message = "必须提供用户 ID 列表")
    @UniqueElements(message = "用户 ID 不能重复")
    @Size(min = 1, message = "用户 ID 至少需要 {min} 项")
    List<@NotNull(message = "用户 ID 不能为空") @Positive(message = "用户 ID 必须大于 0") Long> userIds,
    @NotNull(message = "必须提供角色 ID 列表")
    @UniqueElements(message = "角色 ID 不能重复")
    @Size(min = 1, message = "角色 ID 至少需要 {min} 项")
    List<@NotNull(message = "角色 ID 不能为空") @Positive(message = "角色 ID 必须大于 0") Long> roleIds,
    @NotNull(message = "授权操作不能为空")
    AssignmentAction action) {
}
