package com.rbac2.unified.service.fullpower.domain.collaboration;

import com.rbac2.unified.service.fullpower.domain.model.AuthorizationConstraints;
import com.rbac2.unified.service.fullpower.domain.repository.AuthorizationRuleRepository;
import com.rbac2.unified.service.fullpower.domain.repository.DepartmentRepository;
import com.rbac2.unified.service.fullpower.domain.repository.LoginSessionRepository;
import com.rbac2.unified.service.fullpower.domain.repository.RoleRepository;
import com.rbac2.unified.service.fullpower.domain.repository.UserRepository;
import com.rbac2.unified.service.port.auth.TokenService;
import com.rbac2.unified.service.port.common.PasswordHasher;

/** 用户执行操作时使用的协作者。 */
public record UserDependencies(
    UserRepository users,
    LoginSessionRepository sessions,
    PasswordHasher hasher,
    TokenService tokens,
    DepartmentRepository departments,
    RoleRepository roles,
    AuthorizationRuleRepository rules,
    AuthorizationConstraints constraints) {
}
