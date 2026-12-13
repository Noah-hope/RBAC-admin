package com.rbac2.unified.service.port.user.result;

/** 供业务系统逐层选择的部门。 */
public record IdentityDepartmentResult(long id, String code, String name, Long parentId, boolean hasChildren) {}
