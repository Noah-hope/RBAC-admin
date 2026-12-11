package com.rbac2.unified.service.port.user.result;

/** 部门选人结果，含用户所属部门。 */
public record IdentityDepartmentUserResult(
    String userId, String no, String name, long departmentId, String departmentName) {}
