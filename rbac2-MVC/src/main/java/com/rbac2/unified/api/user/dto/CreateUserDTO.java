package com.rbac2.unified.api.user.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;

/** 创建用户。 */
public record CreateUserDTO(
    @NotNull(message = "用户名不能为空")
    @Size(min = 1, max = 32, message = "用户名长度须为 {min} 至 {max} 个字符")
    @Pattern(regexp = "^\\S+$", message = "用户名格式不正确")
    String username,
    @Size(min = 1, max = 24, message = "姓名长度须为 {min} 至 {max} 个字符")
    @NotBlank(message = "姓名不能为空")
    String name,
    @NotBlank(message = "手机号不能为空")
    @Size(max = 24, message = "手机号不能超过 {max} 个字符")
    String phone,
    @NotNull(message = "部门 ID 不能为空")
    @Positive(message = "部门 ID 必须大于 0")
    Long departmentId,
    @NotEmpty(message = "初始密码不能为空")
    String initialPassword) {

  /** 避免输出凭据和个人信息。 */
  @Override
  public String toString() {
    return "CreateUserDTO[已隐藏]";
  }
}
