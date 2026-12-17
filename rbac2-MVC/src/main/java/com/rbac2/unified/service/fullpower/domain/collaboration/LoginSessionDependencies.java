package com.rbac2.unified.service.fullpower.domain.collaboration;

import com.rbac2.unified.service.fullpower.domain.repository.LoginSessionRepository;

/** 由目录装配的登录会话协作者。 */
public record LoginSessionDependencies(
    LoginSessionRepository sessions) {
}
