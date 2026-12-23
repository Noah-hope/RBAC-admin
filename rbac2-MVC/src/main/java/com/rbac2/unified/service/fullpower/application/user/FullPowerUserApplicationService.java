package com.rbac2.unified.service.fullpower.application.user;

import com.rbac2.unified.service.port.common.PageResult;
import com.rbac2.unified.service.port.common.ResourceStatus;
import com.rbac2.unified.service.port.user.UserUseCase;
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
import java.util.Set;
import lombok.RequiredArgsConstructor;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** 用户用例的事务入口，管理者负责范围检查与批量授权。 */
@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
@ConditionalOnProperty(name = "app.backend-strategy", havingValue = "fullpower")
public class FullPowerUserApplicationService implements UserUseCase {

  private final UserCatalogService catalog;

  /** 在管理范围内按部门、直接角色、用户状态和关键词筛选。 */
  @Override
  public PageResult<UserResult> listUsers(ListUsersQuery query) {
    return catalog.listUsers(query);
  }

  /** 在管理范围内创建未分配角色的用户。 */
  @Override
  @Transactional
  public UserResult createUser(CreateUserCommand command) {
    return catalog.toResult(catalog.createUser(command));
  }

  /** 查询管理范围内的用户。 */
  @Override
  public UserResult getUser(Long userId) {
    return catalog.toResult(catalog.currentUser().viewUser(userId));
  }

  /** 【GRASP 13.3 控制器】应用服务通过目录取得当前管理者，委托其校验调动范围并保存目标用户的资料，保留直接角色。 */
  @Override
  @Transactional
  public UserResult updateUser(Long userId, UpdateUserCommand command) {
    return catalog.toResult(catalog.currentUser().reviseAccount(userId, command.username(), command.name(),
        command.phone(), command.departmentId(), command.password()));
  }

  /** 删除符合条件的用户及其所有会话。 */
  @Override
  @Transactional
  public void deleteUser(Long userId) {
    catalog.currentUser().deleteAccount(userId);
  }

  /** 启停账号时重算角色占用。 */
  @Override
  @Transactional
  public UserResult changeUserStatus(Long userId, ResourceStatus status) {
    return catalog.toResult(catalog.currentUser().changeAccountStatus(userId, status));
  }

  /** 替换用户的直接角色，停用角色仍可保留配置。 */
  @Override
  @Transactional
  public UserResult replaceUserRoles(Long userId, List<Long> roleIds) {
    return catalog.toResult(catalog.currentUser().assignRoles(userId, Set.copyOf(roleIds)));
  }

  /** 先逐人检查范围并形成候选结果，再统一校验并保存有变化的用户。 */
  @Override
  @Transactional
  public AssignmentResult batchAssignRoles(BatchAssignRolesCommand command) {
    return new AssignmentResult(catalog.currentUser().batchAssignRoles(
        command.userIds(), Set.copyOf(command.roleIds()), command.action()));
  }

  /** 管理者可以查看用户的全部配置及生效情况。 */
  @Override
  public UserAuthorizationResult getUserAuthorization(Long userId, Long applicationId) {
    return catalog.describeAuthorization(catalog.currentUser().viewUser(userId),
        applicationId, true);
  }

  /** 本人只查看生效的授权。 */
  @Override
  public UserAuthorizationResult getMyAuthorization(Long applicationId) {
    return catalog.describeAuthorization(catalog.currentUser(), applicationId, false);
  }

  /** 查询本人在目标应用的登录和接口访问资格。 */
  @Override
  public AccessPreviewResult previewMyAccess(PreviewMyAccessQuery query) {
    return catalog.previewMyAccess(query);
  }
}
