package com.rbac2.unified.service.port.department.result;

import java.util.List;

/**
 * 完整部门树的用例结果。
 *
 * @param departments 顶级部门及其下级
 */
public record DepartmentTreeResult(List<DepartmentNodeResult> departments) {}
