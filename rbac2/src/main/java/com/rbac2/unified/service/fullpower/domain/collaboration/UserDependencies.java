package com.rbac2.unified.service.fullpower.domain.collaboration;

import com.rbac2.unified.service.fullpower.domain.gateway.AuthorizationChanges;
import com.rbac2.unified.service.fullpower.domain.gateway.LoginIdentityGateway;
import com.rbac2.unified.service.fullpower.domain.model.ApplicationAdmission;
import com.rbac2.unified.service.fullpower.domain.model.DepartmentTree;
import com.rbac2.unified.service.fullpower.domain.model.PermissionSettlement;
import com.rbac2.unified.service.fullpower.domain.repository.ManagedUserRepository;
import com.rbac2.unified.service.fullpower.domain.repository.UserRoleRepository;
import com.rbac2.unified.service.port.audit.gateway.OperationLogWriter;
import com.rbac2.unified.service.port.auth.gateway.LoginAttemptGuard;
import com.rbac2.unified.service.port.auth.gateway.PasswordHasher;

/**
 * FullPower 用户领域对象使用的协作依赖集合。
 *
 * <p>完全对齐老师项目的 {@code domain.collaboration.*Dependencies} 风格：集中收拢仓储、网关和协作端口，
 * 不依赖 Spring 框架，由 {@code UserCatalogService} 在创建或恢复 {@code User} 时统一装配注入。
 */
public record UserDependencies(
    ManagedUserRepository users,
    UserRoleRepository assignments,
    LoginIdentityGateway identity,
    LoginAttemptGuard attempts,
    ApplicationAdmission admission,
    DepartmentTree departments,
    PasswordHasher passwords,
    AuthorizationChanges constraints,
    PermissionSettlement settlement,
    OperationLogWriter audit) {}
