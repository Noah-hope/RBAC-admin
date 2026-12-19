package com.rbac2.webflux.infrastructure.persistence.entity;

import com.rbac2.webflux.service.port.common.ResourceStatus;
import org.springframework.data.annotation.Id;
import org.springframework.data.relational.core.mapping.Table;

/** 菜单或按钮的只读映射。 */
@Table("sys_permission")
public record PermissionEntity(
    @Id
    Long id,
    Long applicationId,
    Long parentId,
    String code,
    ResourceStatus status) {
}
