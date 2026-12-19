package com.rbac2.webflux.service.port.common;

/** 由会话认证产生的可信身份。 */
public record CurrentIdentity(Long userId, String applicationCode) {
}
