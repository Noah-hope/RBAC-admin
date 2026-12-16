package com.rbac2.unified.service.port.auth.result;

/** 从有效会话取得的调用人及唯一目标应用，不能从请求体绑定。 */
public record AuthenticatedSessionResult(
        Long userId,
        String applicationCode) {
}
