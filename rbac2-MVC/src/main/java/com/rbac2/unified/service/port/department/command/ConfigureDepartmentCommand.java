package com.rbac2.unified.service.port.department.command;

/** 部门名称与直属上级。 */
public record ConfigureDepartmentCommand(String name, Long parentId) {
}
