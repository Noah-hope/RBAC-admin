package com.rbac2.unified.service.port.shared.result;

/**
 * 接口权限检查的用例结果。
 *
 * @param operationId 被检查接口的操作标识
 * @param allowed 可以调用时为 true
 */
public record ApiCheckResult(String operationId, boolean allowed) {}
