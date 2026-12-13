package com.rbac2.unified.service.port.auth;

import com.rbac2.unified.service.port.auth.query.ApplicationAccessQuery;
import com.rbac2.unified.service.port.auth.result.ApplicationAccessResult;
import com.rbac2.unified.service.port.auth.result.CurrentUserResult;
import com.rbac2.unified.service.port.permission.result.MyPermissionsResult;
import com.rbac2.unified.service.port.shared.result.ApiCheckResult;
import com.rbac2.unified.service.port.shared.result.PermissionCheckResult;
import com.rbac2.unified.service.shared.ManagementFailure;
import com.rbac2.unified.service.shared.SessionUser;

/** 定义身份查询、应用权限检查和管理接口守卫的共同契约。 */
public interface PermissionCheckUseCase {
  /**
   * 预览当前用户的应用登录权与业务接口授权。
   *
   * @param userId 当前用户 ID
   * @param query 目标应用、可选接口标识及分页条件
   * @return 应用登录权及接口选项或指定接口的授权结果
   * @throws ManagementFailure 应用不存在或指定接口未登记时为 NOT_FOUND
   */
  ApplicationAccessResult applicationAccess(long userId, ApplicationAccessQuery query);

  /**
   * 当前用户的业务角色和按应用组织的菜单、按钮权限，每项都列出来源角色。
   *
   * @param userId 用户 ID
   * @return 我的权限
   */
  MyPermissionsResult mine(long userId);

  /**
   * 返回当前用户在目标应用中的角色和有效权限。启用映射时，角色码独立于权限计算。
   *
   * @param actor 当前操作人
   * @param code 应用编码
   * @return 当前用户信息
   * @throws ManagementFailure 应用不存在时为 NOT_FOUND
   */
  CurrentUserResult current(SessionUser actor, String code);

  /**
   * 判断用户在某应用中是否拥有指定权限编码。
   *
   * @param user 用户 ID
   * @param app 应用编码
   * @param code 权限编码
   * @return 检查结果
   * @throws ManagementFailure 应用不存在时为 NOT_FOUND
   */
  PermissionCheckResult checkPermission(long user, String app, String code);

  /**
   * 判断用户能否调用某应用登记的 API：拥有任一关联权限即可调用。
   *
   * <p>本系统的自助接口对所有已登录用户开放，但仍要求 API 已登记。
   *
   * @param user 用户 ID
   * @param app 应用编码
   * @param operation API 的 operationId
   * @return 检查结果
   * @throws ManagementFailure 应用不存在或 API 未登记时为 NOT_FOUND
   */
  ApiCheckResult checkApi(long user, String app, String operation);

  /**
   * 守卫本系统的管理接口：按请求方法和路径找到登记的 API，再检查调用权限。
   *
   * @param user 用户 ID
   * @param method HTTP 方法
   * @param path 路径模板
   * @throws ManagementFailure API 未登记或没有调用权限时为 FORBIDDEN
   */
  void requireManagementApi(long user, String method, String path);
}
