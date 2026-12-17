package com.rbac2.unified.service.fullpower.domain.collaboration;

import com.rbac2.unified.service.fullpower.domain.repository.LoginSessionRepository;
import com.rbac2.unified.service.fullpower.domain.repository.UserRepository;
import com.rbac2.unified.service.port.auth.TokenService;
import com.rbac2.unified.service.port.common.PasswordHasher;

/** 由目录装配的用户协作者。 */
public record UserDependencies(
    UserRepository users,
    LoginSessionRepository sessions,
    PasswordHasher hasher,
    TokenService tokens) {
}
