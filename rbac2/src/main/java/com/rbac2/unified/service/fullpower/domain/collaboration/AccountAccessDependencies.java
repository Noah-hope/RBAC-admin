package com.rbac2.unified.service.fullpower.domain.collaboration;

import com.rbac2.unified.service.fullpower.domain.gateway.AccessDirectory;
import com.rbac2.unified.service.fullpower.domain.repository.RoleRepository;
import com.rbac2.unified.service.port.auth.gateway.AuthorizationCache;

/** 同步鉴权所需的应用、角色及缓存端口。 */
public record AccountAccessDependencies(
    AccessDirectory directory,
    RoleRepository roles,
    AuthorizationCache cache) {}
