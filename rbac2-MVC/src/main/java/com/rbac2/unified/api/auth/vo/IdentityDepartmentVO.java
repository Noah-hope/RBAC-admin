package com.rbac2.unified.api.auth.vo;

/** 供接入方逐级展开的部门节点。 */
public record IdentityDepartmentVO(
    Long id,
    String code,
    String name,
    Long parentId,
    boolean hasChildren) {
}
