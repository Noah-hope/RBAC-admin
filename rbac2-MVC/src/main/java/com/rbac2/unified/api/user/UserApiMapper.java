package com.rbac2.unified.api.user;

import com.rbac2.unified.api.shared.PermissionGrantApiMapper;
import com.rbac2.unified.api.user.dto.BatchAssignRolesDTO;
import com.rbac2.unified.api.user.dto.CreateUserDTO;
import com.rbac2.unified.api.user.dto.UpdateUserDTO;
import com.rbac2.unified.api.user.vo.AccessPreviewVO;
import com.rbac2.unified.api.user.vo.AssignmentVO;
import com.rbac2.unified.api.user.vo.UserAuthorizationVO;
import com.rbac2.unified.api.user.vo.UserVO;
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
import lombok.AccessLevel;
import lombok.NoArgsConstructor;

/** 用户模块的请求与响应映射。 */
@NoArgsConstructor(access = AccessLevel.PRIVATE)
public final class UserApiMapper {

  /** 组装查询条件。 */
  public static ListUsersQuery toListUsersQuery(
      String keyword, Long departmentId, boolean includeChildren, Long roleId,
      ResourceStatus status, long page, int pageSize) {
    return new ListUsersQuery(keyword, departmentId, includeChildren, roleId, status, page, pageSize);
  }

  /** 将请求转换为用户创建命令。 */
  public static CreateUserCommand toCommand(CreateUserDTO input) {
    return new CreateUserCommand(
        input.username(), input.name(), input.phone(), input.departmentId(), input.initialPassword());
  }

  /** 将请求转换为用户更新命令。 */
  public static UpdateUserCommand toCommand(UpdateUserDTO input) {
    return new UpdateUserCommand(
        input.username(), input.name(), input.phone(), input.departmentId(), input.password());
  }

  /** 将请求转换为批量角色分配命令。 */
  public static BatchAssignRolesCommand toCommand(BatchAssignRolesDTO input) {
    return new BatchAssignRolesCommand(
        input.userIds(), input.roleIds(), input.action());
  }

  /** 组装查询条件。 */
  public static PreviewMyAccessQuery toPreviewMyAccessQuery(String applicationCode, String operationId) {
    return new PreviewMyAccessQuery(applicationCode, operationId);
  }

  /** 将用例结果转换为响应。 */
  public static AccessPreviewVO toVO(AccessPreviewResult result) {
    return new AccessPreviewVO(
        result.loginAllowed(),
        result.operationIds());
  }

  /** 将用例结果转换为响应。 */
  public static AssignmentVO toVO(AssignmentResult result) {
    return new AssignmentVO(
        result.changedUserIds());
  }

  /** 将用例结果转换为响应。 */
  public static UserAuthorizationVO toVO(UserAuthorizationResult result) {
    return new UserAuthorizationVO(
        result.roles().stream().map(item -> new UserAuthorizationVO.AssignedRole(
            item.roleId(), item.roleName(), item.direct(), item.inherited(),
            item.effective(), item.inheritedEffective())).toList(),
        result.permissions().stream().map(PermissionGrantApiMapper::toVO).toList());
  }

  /** 将用例结果转换为响应。 */
  public static UserVO toVO(UserResult result) {
    return new UserVO(
        result.id(),
        result.status(),
        result.username(),
        result.name(),
        result.phone(),
        result.departmentId(),
        result.roleIds());
  }
}
