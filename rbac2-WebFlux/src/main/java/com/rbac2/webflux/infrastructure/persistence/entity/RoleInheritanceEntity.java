package com.rbac2.webflux.infrastructure.persistence.entity;

import org.springframework.data.relational.core.mapping.Table;

/** 角色的直接上级的只读映射。 */
@Table("sys_role_inheritance")
public record RoleInheritanceEntity(
    Long roleId,
    Long parentRoleId) {
}
