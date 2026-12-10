package com.rbac.rbac1unified.service;

import com.rbac.rbac1unified.dto.DepartmentDTO;
import com.rbac.rbac1unified.dto.DepartmentUpdateDTO;
import com.rbac.rbac1unified.vo.DepartmentTreeVO;
import com.rbac.rbac1unified.vo.DepartmentVO;

/** DepartmentService 的共用用例契约，由结构化和 DDD 实现分别提供。 */
public interface DepartmentService {
  /**
   * 查询操作人可见的部门树：总管理员从顶层部门开始，部门管理员从本部门开始。
   *
   * @param actor 当前操作人，必须是管理员
   * @return 部门树
   */
  DepartmentTreeVO listTree(SessionUser actor);

  /**
   * 新增部门。
   *
   * @param actor 当前操作人，必须是总管理员
   * @param request 部门名称和可选的上级部门
   * @return 新增的部门
   * @throws ManagementFailure 上级部门不存在时为 NOT_FOUND
   */
  DepartmentVO create(SessionUser actor, DepartmentDTO request);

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
  DepartmentVO update(SessionUser actor, long id, DepartmentUpdateDTO request);
}
