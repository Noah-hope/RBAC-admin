package com.rbac2.unified.service.port.department.result;

/**
 * 部门的用例结果。
 *
 * @param id 部门 ID
 * @param name 部门名称
 * @param parentId 上级部门 ID，顶级部门为 null
 */
public record DepartmentResult(long id, String name, Long parentId) {}
