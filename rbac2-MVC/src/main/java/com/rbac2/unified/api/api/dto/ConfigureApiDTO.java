package com.rbac2.unified.api.api.dto;

import com.rbac2.unified.api.shared.request.IdentifierPatterns;
import com.rbac2.unified.service.port.common.RequestMethod;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;
import java.util.List;
import org.hibernate.validator.constraints.UniqueElements;

/** 登记或修改接口。 */
public record ConfigureApiDTO(
    @NotNull(message = "接口标识不能为空")
    @Size(min = 1, max = 128, message = "接口标识长度须为 {min} 至 {max} 个字符")
    @Pattern(regexp = IdentifierPatterns.PATH_IDENTIFIER, message = "接口标识格式不正确")
    String operationId,
    @NotNull(message = "请求方法不能为空")
    RequestMethod httpMethod,
    @NotNull(message = "接口路径不能为空")
    @Size(min = 1, max = 512, message = "接口路径长度须为 {min} 至 {max} 个字符")
    @Pattern(regexp = "^/[^?# ]*$", message = "接口路径必须以 / 开头，且不能包含空格、? 或 #")
    String path,
    @NotNull(message = "必须提供权限 ID 列表")
    @UniqueElements(message = "权限 ID 不能重复")
    List<@NotNull(message = "权限 ID 不能为空") @Positive(message = "权限 ID 必须大于 0") Long> permissionIds) {
}
