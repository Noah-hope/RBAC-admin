package com.rbac2.unified.service.port.common;

/** 当前调用人在会话所属应用内的操作授权。 */
@FunctionalInterface
public interface Authorization {

  /** 按登记的 API 标识检查访问资格，无权时抛出 FORBIDDEN 业务异常。 */
  void requireAccess(String operationId);
}
