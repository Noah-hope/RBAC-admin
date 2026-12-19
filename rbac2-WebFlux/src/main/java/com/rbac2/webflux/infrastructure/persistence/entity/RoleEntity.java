package com.rbac2.webflux.infrastructure.persistence.entity;

import com.rbac2.webflux.service.port.common.ResourceStatus;
import org.springframework.data.annotation.Id;
import org.springframework.data.relational.core.mapping.Table;

/** 角色与直接权限集合签名的只读映射。 */
@Table("sys_role")
public record RoleEntity(
    @Id
    Long id,
    String name,
    ResourceStatus status,
    byte[] permissionSetMac) {
}
