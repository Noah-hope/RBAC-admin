package com.rbac2.webflux.infrastructure.persistence.entity;

import org.springframework.data.relational.core.mapping.Table;

/** 接口关联的权限的只读映射。 */
@Table("sys_api_permission")
public record ApiPermissionEntity(
    Long apiId,
    Long permissionId) {
}
