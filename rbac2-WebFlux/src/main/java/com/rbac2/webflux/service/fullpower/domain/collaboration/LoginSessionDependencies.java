package com.rbac2.webflux.service.fullpower.domain.collaboration;

import com.rbac2.webflux.service.fullpower.domain.repository.BusinessApplicationRepository;
import com.rbac2.webflux.service.fullpower.domain.repository.UserRepository;

/** 登录会话校验所需的领域协作者。 */
public record LoginSessionDependencies(
    UserRepository users,
    BusinessApplicationRepository applications) {
}
