package com.rbac2.webflux.service.port.error;

import lombok.Getter;

/** 仅携带可公开的错误描述。 */
@Getter
public final class BusinessException extends RuntimeException {
  private final ErrorCode errorCode;

  private BusinessException(ErrorCode errorCode, String detail) {
    super(detail);
    this.errorCode = errorCode;
  }

  /** 参数格式或长度不合法。 */
  public static BusinessException invalidInput(String detail) {
    return new BusinessException(ErrorCode.INVALID_INPUT, detail);
  }

  /** 令牌或会话不可用。 */
  public static BusinessException unauthenticated(String detail) {
    return new BusinessException(ErrorCode.UNAUTHENTICATED, detail);
  }
}
