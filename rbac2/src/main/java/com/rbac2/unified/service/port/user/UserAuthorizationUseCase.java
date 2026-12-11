package com.rbac2.unified.service.port.user;

import com.rbac2.unified.service.port.user.command.ChangeUserRolesCommand;
import com.rbac2.unified.service.port.user.result.BatchRoleResult;
import com.rbac2.unified.service.port.user.result.UserRoleResult;
import com.rbac2.unified.service.shared.ManagementFailure;
import com.rbac2.unified.service.shared.SessionUser;
import java.util.List;

/** UserAuthorizationUseCase 的共用用例契约，由结构化和 DDD 实现分别提供。 */
public interface UserAuthorizationUseCase {
  /**
   * 把用户的业务角色替换为给定集合，只增删发生变化的关联；没有变化时不写操作记录。
   *
   * @param actor 当前操作人，必须是管理员
   * @param userId 用户 ID
   * @param roleIds 新的业务角色 ID
   * @return 用户及替换后的角色 ID，升序
   * @throws ManagementFailure 用户或角色不存在为 NOT_FOUND，用户超出管理范围为 OUTSIDE_MANAGEMENT_SCOPE，
   *     包含非业务角色为 INVALID_REQUEST
   */
  UserRoleResult replace(SessionUser actor, long userId, List<Long> roleIds);

  /**
   * 为多个用户批量分配（GRANT）或撤销业务角色。
   *
   * <p>只统计实际发生变化的用户，操作记录为每个受影响的用户保存快照。
   *
   * @param actor 当前操作人，必须是管理员
   * @param request 动作、用户 ID 和角色 ID
   * @return 动作和受影响的用户数
   * @throws ManagementFailure 用户或角色不存在、用户超出管理范围或包含非业务角色
   */
  BatchRoleResult batch(SessionUser actor, ChangeUserRolesCommand request);
}
