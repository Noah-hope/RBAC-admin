package com.rbac2.webflux.infrastructure.persistence.entity;

import org.springframework.data.relational.core.mapping.Table;

/** 直接授权的只读映射。 */
@Table("sys_role_permission")
public record RolePermissionEntity(
    Long roleId,
    Long permissionId) {
}
