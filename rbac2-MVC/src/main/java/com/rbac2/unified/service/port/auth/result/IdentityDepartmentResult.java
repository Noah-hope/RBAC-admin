package com.rbac2.unified.service.port.auth.result;

/** 供接入方逐级展开的部门节点。 */
public record IdentityDepartmentResult(
    Long id,
    String code,
    String name,
    Long parentId,
    boolean hasChildren) {
}
