package com.rbac2.unified.service.port.department.result;

/** 部门树平铺节点，根部门的 parentId 为空。 */
public record DepartmentResult(Long id, String name, Long parentId) {
}
