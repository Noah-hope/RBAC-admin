package com.rbac.rbac1unified.service;

import com.rbac.rbac1unified.dto.ApplicationCreateDTO;
import com.rbac.rbac1unified.dto.ApplicationRenameDTO;
import com.rbac.rbac1unified.dto.PermissionCreateDTO;
import com.rbac.rbac1unified.dto.PermissionUpdateDTO;
import com.rbac.rbac1unified.vo.ApplicationPermissionsVO;
import com.rbac.rbac1unified.vo.ApplicationVO;
import com.rbac.rbac1unified.vo.PageVO;
import com.rbac.rbac1unified.vo.PermissionVO;

/** ApplicationService 的共用用例契约，由结构化和 DDD 实现分别提供。 */
public interface ApplicationService {
  /**
   * 分页查询已登记的应用。
   *
   * @param actor 当前操作人，必须是总管理员
   * @param page 页码，从 1 开始
   * @param pageSize 每页条数
   * @return 按 ID 排序的一页应用
   */
  PageVO<ApplicationVO> list(SessionUser actor, int page, int pageSize);

  /**
   * 登记应用。未给出应用编码时生成随机编码。
   *
   * @param actor 当前操作人，必须是总管理员
   * @param request 应用名称和可选编码
   * @return 登记后的应用
   * @throws ManagementFailure 应用名称重复时为 DUPLICATE
   */
  ApplicationVO create(SessionUser actor, ApplicationCreateDTO request);

  /**
   * 修改应用名称。名称未变化时不保存也不写操作记录。
   *
   * @param actor 当前操作人，必须是总管理员
   * @param applicationId 应用 ID
   * @param request 新名称
   * @return 修改后的应用
   * @throws ManagementFailure 应用不存在为 NOT_FOUND，名称重复为 DUPLICATE
   */
  ApplicationVO rename(SessionUser actor, long applicationId, ApplicationRenameDTO request);

  /**
   * 查询应用的权限树。
   *
   * @param actor 当前操作人，必须是总管理员
   * @param applicationId 应用 ID
   * @return 菜单及其下按钮
   * @throws ManagementFailure 应用不存在时为 NOT_FOUND
   */
  ApplicationPermissionsVO permissionTree(SessionUser actor, long applicationId);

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
  PermissionVO createPermission(
      SessionUser actor, long applicationId, PermissionCreateDTO request);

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
  PermissionVO updatePermission(
      SessionUser actor, long applicationId, long permissionId, PermissionUpdateDTO request);

  /**
   * 查询权限详情及关联的 API。
   *
   * @param actor 当前操作人，必须是总管理员
   * @param app 应用 ID
   * @param id 权限 ID
   * @return 权限详情
   * @throws ManagementFailure 权限不存在或不属于该应用时为 NOT_FOUND
   */
  PermissionVO getPermission(SessionUser actor, long app, long id);
}
