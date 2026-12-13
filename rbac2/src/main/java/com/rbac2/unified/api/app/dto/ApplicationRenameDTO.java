package com.rbac2.unified.api.app.dto;

import com.fasterxml.jackson.annotation.JsonIgnore;
import jakarta.validation.constraints.AssertTrue;
import jakarta.validation.constraints.Pattern;
import org.hibernate.validator.constraints.CodePointLength;

/**
 * 修改应用名称的请求体。
 *
 * @param name 新名称，必填且不超过 24 个字符
 */
public record ApplicationRenameDTO(
    @CodePointLength(min = 1, max = 24)
    String name,
    @Pattern(regexp = "ACTIVE|DISABLED")
    String status) {
  /** 部分更新至少包含一个有效字段。 */
  @JsonIgnore
  @AssertTrue
  public boolean isValidPatch() {
    return name != null || status != null;
  }
}
