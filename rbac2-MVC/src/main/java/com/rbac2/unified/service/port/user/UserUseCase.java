package com.rbac2.unified.service.port.user;

import com.rbac2.unified.service.port.common.PageResult;
import com.rbac2.unified.service.port.common.ResourceStatus;
import com.rbac2.unified.service.port.user.command.BatchAssignRolesCommand;
import com.rbac2.unified.service.port.user.command.CreateUserCommand;
import com.rbac2.unified.service.port.user.command.UpdateUserCommand;
import com.rbac2.unified.service.port.user.query.ListUsersQuery;
import com.rbac2.unified.service.port.user.query.PreviewMyAccessQuery;
import com.rbac2.unified.service.port.user.result.AccessPreviewResult;
import com.rbac2.unified.service.port.user.result.AssignmentResult;
import com.rbac2.unified.service.port.user.result.UserAuthorizationResult;
import com.rbac2.unified.service.port.user.result.UserResult;
import java.util.List;

/** 用户管理和角色分配受部门范围限制。本人可查询自己的授权并预览应用访问资格。 */
public interface UserUseCase {

  /** 仅返回管理范围内的用户；指定部门时按 includeChildren 决定是否含下级。 */
  PageResult<UserResult> listUsers(ListUsersQuery query);

  /** 用户名全局唯一，手机号选填，返回值不含密码。 */
  UserResult createUser(CreateUserCommand command);

  /** 查询管理范围内单个用户的资料与直接角色，越界拒绝。 */
  UserResult getUser(Long userId);

  /** 调出与调入部门均须在管理范围内，跨部门调动保留原角色；phoneSpecified 区分省略与清空。 */
  UserResult updateUser(Long userId, UpdateUserCommand command);

  /** 删除前须先解除全部直接角色；删除时注销该用户全部会话。 */
  void deleteUser(Long userId);

  /** 启停账号；状态变更须满足当前启用的授权约束。 */
  UserResult changeUserStatus(Long userId, ResourceStatus status);

  /** 全量替换直接角色，空列表撤销全部；立即生效并校验授权约束。 */
  UserResult replaceUserRoles(Long userId, List<Long> roleIds);

  /** 逐人校验管理范围并按整批最终结果校验约束，任一失败整批回滚。 */
  AssignmentResult batchAssignRoles(BatchAssignRolesCommand command);

  /** 仅可查询管理范围内的用户，越界拒绝；applicationId 为空时返回全部应用。 */
  UserAuthorizationResult getUserAuthorization(Long userId, Long applicationId);

  /** 查询当前登录人本人的有效权限及来源，普通用户也可调用。 */
  UserAuthorizationResult getMyAuthorization(Long applicationId);

  /** 仅在权限管理系统预览本人在目标应用的登录权与可调用接口，不签发令牌。 */
  AccessPreviewResult previewMyAccess(PreviewMyAccessQuery query);
}
