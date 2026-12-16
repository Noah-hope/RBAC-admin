package com.rbac2.unified.service.port.app.result;

import com.rbac2.unified.service.port.common.ResourceStatus;

/** 接入应用及启停状态。 */
public record ApplicationResult(Long id, ResourceStatus status, String name, String code) {
}
