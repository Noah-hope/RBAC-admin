package com.rbac2.webflux.infrastructure.persistence.entity;

import org.springframework.data.annotation.Id;
import org.springframework.data.relational.core.mapping.Table;

/** 接口标识的只读映射。 */
@Table("sys_api")
public record ApiEntity(
    @Id
    Long id,
    Long applicationId,
    String operationId) {
}
