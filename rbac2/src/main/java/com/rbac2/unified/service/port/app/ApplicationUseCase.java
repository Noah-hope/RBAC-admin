package com.rbac2.unified.service.port.app;

import com.rbac2.unified.service.port.app.command.CreateApplicationCommand;
import com.rbac2.unified.service.port.app.command.UpdateApplicationCommand;
import com.rbac2.unified.service.port.app.query.ListApplicationsQuery;
import com.rbac2.unified.service.port.app.result.ApplicationPermissionsResult;
import com.rbac2.unified.service.port.app.result.ApplicationResult;
import com.rbac2.unified.service.port.permission.command.CreatePermissionCommand;
import com.rbac2.unified.service.port.permission.command.UpdatePermissionCommand;
import com.rbac2.unified.service.port.permission.result.PermissionResult;
import com.rbac2.unified.service.port.shared.result.PageResult;
import com.rbac2.unified.service.shared.ManagementFailure;
import com.rbac2.unified.service.shared.SessionUser;

/** ApplicationUseCase 的共用用例契约，由结构化和 DDD 实现分别提供。 */
public interface ApplicationUseCase {
  /**
   * 分页查询已登记的应用。
   *
   * @param actor 当前操作人，必须是总管理员
   * @param query 查询条件和分页信息
   * @return 按 ID 排序的一页应用
   */
  PageResult<ApplicationResult> list(SessionUser actor, ListApplicationsQuery query);

  /**
   * 登记应用。未给出应用编码时生成随机编码。
   *
   * @param actor 当前操作人，必须是总管理员
   * @param request 应用名称和可选编码
   * @return 登记后的应用
   * @throws ManagementFailure 应用名称重复时为 DUPLICATE
   */
  ApplicationResult create(SessionUser actor, CreateApplicationCommand request);

  /**
   * 修改应用名称。名称未变化时不保存也不写操作记录。
   *
   * @param actor 当前操作人，必须是总管理员
   * @param applicationId 应用 ID
   * @param request 新名称
   * @return 修改后的应用
   * @throws ManagementFailure 应用不存在为 NOT_FOUND，名称重复为 DUPLICATE
   */
  ApplicationResult rename(SessionUser actor, long applicationId, UpdateApplicationCommand request);

  /**
   * 查询应用的权限树。
   *
   * @param actor 当前操作人，必须是总管理员
   * @param applicationId 应用 ID
   * @return 菜单及其下按钮
   * @throws ManagementFailure 应用不存在时为 NOT_FOUND
   */
  ApplicationPermissionsResult permissionTree(SessionUser actor, long applicationId);

  /**
   * 在应用下新增权限。
   *
   * <p>菜单不能有上级，按钮的上级必须是同一应用的菜单。在本系统（权限中心）新增的权限自动授予总管理员角色，
   * 保证总管理员始终能调用全部管理接口。
   *
   * @param actor 当前操作人，必须是总管理员
   * @param applicationId 应用 ID
   * @param request 权限资料和关联的 API
   * @return 新增的权限
   * @throws ManagementFailure 应用不存在为 NOT_FOUND，上级不合法或 API 不属于该应用为 INVALID_REQUEST，
   *     权限标识重复为 DUPLICATE
   */
  PermissionResult createPermission(
      SessionUser actor, long applicationId, CreatePermissionCommand request);

  /**
   * 部分修改权限的名称、标识或 API 关联；只有实际变化的项写入操作记录。
   *
   * @param actor 当前操作人，必须是总管理员
   * @param applicationId 应用 ID
   * @param permissionId 权限 ID
   * @param request 要修改的字段，至少一项
   * @return 修改后的权限
   * @throws ManagementFailure 应用或权限不存在为 NOT_FOUND，没有任何字段或 API 不合法为 INVALID_REQUEST，
   *     权限标识重复为 DUPLICATE
   */
  PermissionResult updatePermission(
      SessionUser actor, long applicationId, long permissionId, UpdatePermissionCommand request);

  /**
   * 查询权限详情及关联的 API。
   *
   * @param actor 当前操作人，必须是总管理员
   * @param app 应用 ID
   * @param id 权限 ID
   * @return 权限详情
   * @throws ManagementFailure 权限不存在或不属于该应用时为 NOT_FOUND
   */
  PermissionResult getPermission(SessionUser actor, long app, long id);
}
