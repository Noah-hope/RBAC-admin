package com.rbac2.unified.service.port.department;

import com.rbac2.unified.service.port.department.command.CreateDepartmentCommand;
import com.rbac2.unified.service.port.department.command.UpdateDepartmentCommand;
import com.rbac2.unified.service.port.department.result.DepartmentResult;
import com.rbac2.unified.service.port.department.result.DepartmentTreeResult;
import com.rbac2.unified.service.shared.ManagementFailure;
import com.rbac2.unified.service.shared.SessionUser;

/** DepartmentUseCase 的共用用例契约，由结构化和 DDD 实现分别提供。 */
public interface DepartmentUseCase {
  /**
   * 查询操作人可见的部门树：总管理员从顶层部门开始，部门管理员从本部门开始。
   *
   * @param actor 当前操作人，必须是管理员
   * @return 部门树
   */
  DepartmentTreeResult listTree(SessionUser actor);

  /**
   * 新增部门。
   *
   * @param actor 当前操作人，必须是总管理员
   * @param request 部门名称和可选的上级部门
   * @return 新增的部门
   * @throws ManagementFailure 上级部门不存在时为 NOT_FOUND
   */
  DepartmentResult create(SessionUser actor, CreateDepartmentCommand request);

  /**
   * 修改部门名称或上级部门；上级部门显式传 {@code null} 表示移到顶层。
   *
   * <p>新的上级不能是本部门或其下级部门，否则会形成环。只有实际变化的项写入操作记录。
   *
   * @param actor 当前操作人，必须是总管理员
   * @param id 部门 ID
   * @param request 要修改的字段，至少一项
   * @return 修改后的部门
   * @throws ManagementFailure 部门或上级部门不存在为 NOT_FOUND，没有任何字段或形成环为 INVALID_REQUEST
   */
  DepartmentResult update(SessionUser actor, long id, UpdateDepartmentCommand request);
}
