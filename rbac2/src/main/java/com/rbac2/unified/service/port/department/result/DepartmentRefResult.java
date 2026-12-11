package com.rbac2.unified.service.port.department.result;

/**
 * 被引用的部门。
 *
 * @param id 部门 ID
 * @param name 部门名称
 */
public record DepartmentRefResult(long id, String name) {}
