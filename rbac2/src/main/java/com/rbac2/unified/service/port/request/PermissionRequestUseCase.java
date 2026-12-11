package com.rbac2.unified.service.port.request;

import com.rbac2.unified.service.port.request.command.ReviewPermissionRequestCommand;
import com.rbac2.unified.service.port.request.command.SubmitPermissionRequestCommand;
import com.rbac2.unified.service.port.request.query.ListPermissionRequestsQuery;
import com.rbac2.unified.service.port.request.result.PermissionRequestResult;
import com.rbac2.unified.service.port.request.result.RequestablePermissionsResult;
import com.rbac2.unified.service.port.shared.result.PageResult;
import com.rbac2.unified.service.shared.ManagementFailure;
import com.rbac2.unified.service.shared.SessionUser;

/** PermissionRequestUseCase 的共用用例契约，由结构化和 DDD 实现分别提供。 */
public interface PermissionRequestUseCase {
  /**
   * 列出当前用户可以申请的权限，按应用和菜单分组。
   *
   * <p>尚未拥有的菜单作为整组申请；已拥有的菜单下列出尚未拥有的按钮。
   *
   * @param actor 当前操作人
   * @return 按应用 ID 排序的可申请权限
   */
  RequestablePermissionsResult requestable(SessionUser actor);

  /**
   * 提交权限申请。
   *
   * <p>已拥有的权限、已有待审核申请的权限不能再申请；按钮只能在已拥有所属菜单后申请。
   *
   * @param actor 当前操作人
   * @param input 申请的权限和理由
   * @return 提交后的申请
   * @throws ManagementFailure 权限不存在为 NOT_FOUND，属于固定管理员职责为 FORBIDDEN，不满足申请条件为 CONFLICT
   */
  PermissionRequestResult submit(SessionUser actor, SubmitPermissionRequestCommand input);

  /**
   * 分页查询权限申请。
   *
   * <p>REVIEW 模式供管理员审核：总管理员看全部，部门管理员看管理范围内用户的申请；其他模式只看自己提交的申请。
   *
   * @param actor 当前操作人
   * @param query 查询条件和分页信息
   * @return 按提交时间倒序的一页申请
   * @throws ManagementFailure REVIEW 模式下操作人不是管理员时为 FORBIDDEN
   */
  PageResult<PermissionRequestResult> list(SessionUser actor, ListPermissionRequestsQuery query);

  /**
   * 查询申请详情。有权审核时附带可批准的角色选项。
   *
   * @param actor 当前操作人
   * @param id 申请 ID
   * @return 申请详情
   * @throws ManagementFailure 申请不存在或不可见时为 NOT_FOUND
   */
  PermissionRequestResult get(SessionUser actor, long id);

  /**
   * 申请人撤回自己的待审核申请。
   *
   * @param actor 当前操作人
   * @param id 申请 ID
   * @return 撤回后的申请
   * @throws ManagementFailure 申请不存在或不是本人提交为 NOT_FOUND，已处理为 CONFLICT
   */
  PermissionRequestResult withdraw(SessionUser actor, long id);

  /**
   * 审核待处理的申请。
   *
   * <p>申请人在审核前已获得该权限时，申请直接变为「已满足」，不再执行审核决定。批准时为申请人分配所选角色，
   * 该角色必须包含申请的权限且不附带额外权限。
   *
   * @param actor 当前操作人，必须能审核该申请人
   * @param id 申请 ID
   * @param input 审核决定和批准时选择的角色
   * @return 审核后的申请
   * @throws ManagementFailure 申请不存在或不可审核为 NOT_FOUND，已处理为 CONFLICT，所选角色不合适为 INVALID_REQUEST
   */
  PermissionRequestResult review(SessionUser actor, long id, ReviewPermissionRequestCommand input);
}
