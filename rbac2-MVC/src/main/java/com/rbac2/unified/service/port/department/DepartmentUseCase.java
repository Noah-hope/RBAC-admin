package com.rbac2.unified.service.port.department;

import com.rbac2.unified.service.port.department.command.ConfigureDepartmentCommand;
import com.rbac2.unified.service.port.department.result.DepartmentResult;
import java.util.List;

/** 部门组织树管理；系统仅有一个根部门（parentId 为 null）。 */
public interface DepartmentUseCase {

  /** 查询完整部门树节点。 */
  List<DepartmentResult> listDepartments();

  /** 必须指定有效上级部门，不能创建第二个根部门。 */
  DepartmentResult createDepartment(ConfigureDepartmentCommand command);

  /** 查询单个部门详情。 */
  DepartmentResult getDepartment(Long departmentId);

  /** 调整上级时禁止设为自身或任一下级部门（防成环）。 */
  DepartmentResult updateDepartment(Long departmentId, ConfigureDepartmentCommand command);

  /** 仅允许删除无下级部门且无所属用户的非根部门。 */
  void deleteDepartment(Long departmentId);
}
