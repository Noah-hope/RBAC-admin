package com.rbac2.unified.api.auth.dto;

import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import java.util.List;

/** 单应用登录。 */
public record LoginDTO(
    @NotNull(message = "用户名不能为空")
    @Size(min = 1, max = 32, message = "用户名长度须为 {min} 至 {max} 个字符")
    String username,
    @NotEmpty(message = "密码不能为空")
    String password,
    @NotNull(message = "必须指定登录应用")
    @Size(min = 1, max = 1, message = "每次登录只能指定一个应用")
    List<@NotNull(message = "应用编码不能为空")
        @Size(max = 64, message = "应用编码不能超过 {max} 个字符")
        @Pattern(regexp = "^[a-z][a-z0-9-]*$", message = "应用编码格式不正确") String> systems) {

  /** 避免输出凭据和个人信息。 */
  @Override
  public String toString() {
    return "LoginDTO[已隐藏]";
  }
}
