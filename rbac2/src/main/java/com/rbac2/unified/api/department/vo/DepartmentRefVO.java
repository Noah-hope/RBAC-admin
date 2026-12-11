package com.rbac2.unified.api.department.vo;

/**
 * 被引用的部门。
 *
 * @param id 部门 ID
 * @param name 部门名称
 */
public record DepartmentRefVO(long id, String name) {}
