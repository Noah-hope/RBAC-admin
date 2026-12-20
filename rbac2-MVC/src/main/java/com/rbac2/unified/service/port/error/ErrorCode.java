package com.rbac2.unified.service.port.error;

/** 标准错误码，HTTP 状态映射由 API 层负责。 */
public enum ErrorCode {
  INVALID_INPUT,
  UNAUTHENTICATED,
  FORBIDDEN,
  NOT_FOUND,
  CONFLICT,
  CONSTRAINT_VIOLATION,
  IDENTITY_SERVICE_UNAVAILABLE,
  INTERNAL_ERROR
}
