package com.rbac2.unified.api.request.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;
import lombok.AllArgsConstructor;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

/** 提交权限申请时接收待申请的权限及理由。 */

@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
public class PermissionRequestDTO {

  /** 申请的权限 ID。 */
  @NotNull
  @Positive
  private Long permissionId;

  /** 申请理由，不超过 500 个字符。 */
  @NotBlank
  @Size(max = 500)

  private String reason;
}
