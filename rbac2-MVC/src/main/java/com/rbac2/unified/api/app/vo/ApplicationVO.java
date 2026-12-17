package com.rbac2.unified.api.app.vo;

import com.rbac2.unified.service.port.common.ResourceStatus;

/** 接入应用的公开信息。 */
public record ApplicationVO(Long id, ResourceStatus status, String name, String code) {
}
