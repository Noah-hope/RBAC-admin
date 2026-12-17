package com.rbac2.unified.api.auth.vo;

/** 当前会话的鉴权响应。 */
public record PermissionCheckVO(boolean allowed) {
}
