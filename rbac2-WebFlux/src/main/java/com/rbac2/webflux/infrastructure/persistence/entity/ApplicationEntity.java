package com.rbac2.webflux.infrastructure.persistence.entity;

import com.rbac2.webflux.service.port.common.ResourceStatus;
import org.springframework.data.annotation.Id;
import org.springframework.data.relational.core.mapping.Table;

/** 接入应用的只读映射。 */
@Table("sys_application")
public record ApplicationEntity(
    @Id
    Long id,
    String code,
    ResourceStatus status) {
}
