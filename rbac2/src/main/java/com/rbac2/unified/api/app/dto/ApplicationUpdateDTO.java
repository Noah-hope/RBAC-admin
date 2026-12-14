package com.rbac2.unified.api.app.dto;

import com.fasterxml.jackson.annotation.JsonIgnore;
import jakarta.validation.constraints.AssertTrue;
import jakarta.validation.constraints.Pattern;
import org.hibernate.validator.constraints.CodePointLength;

/**
 * 修改应用名称或启停状态的请求体，至少提供一个有效字段。
 *
 * @param name 新名称，长度为 1 至 24 个字符
 * @param status 启停状态，可选值为 ACTIVE 或 DISABLED
 */
public record ApplicationUpdateDTO(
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
