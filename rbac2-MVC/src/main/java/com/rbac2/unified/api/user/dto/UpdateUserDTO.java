package com.rbac2.unified.api.user.dto;

import com.fasterxml.jackson.annotation.JsonIgnore;
import jakarta.validation.constraints.AssertTrue;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;
import java.nio.charset.StandardCharsets;

/** 修改用户资料及所属部门，未提供密码时保留原密码。 */
public record UpdateUserDTO(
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
    @Size(min = 1, message = "密码不能为空")
    String password) {

  /** BCrypt 按 UTF-8 字节数限制密码长度。 */
  @JsonIgnore
  @AssertTrue(message = "密码的 UTF-8 编码不能超过 72 字节")
  public boolean isPasswordLengthValid() {
    return password == null || password.getBytes(StandardCharsets.UTF_8).length <= 72;
  }

  /** 避免输出凭据和个人信息。 */
  @Override
  public String toString() {
    return "UpdateUserDTO[已隐藏]";
  }
}
