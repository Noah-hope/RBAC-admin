package com.rbac2.unified.api.lifecycle.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;

/** 仅更新资源的启用状态。 */
public record StatusUpdateDTO(
    @NotBlank
    @Pattern(regexp = "ACTIVE|DISABLED")
    String status) {}
