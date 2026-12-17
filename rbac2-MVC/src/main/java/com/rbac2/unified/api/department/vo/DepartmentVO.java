package com.rbac2.unified.api.department.vo;

/** 部门树平铺节点，根部门的 parentId 为空。 */
public record DepartmentVO(
    Long id,
    String name,
    Long parentId) {
}
