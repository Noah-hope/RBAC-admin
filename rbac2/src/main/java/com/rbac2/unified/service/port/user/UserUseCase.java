package com.rbac2.unified.service.port.user;

import com.rbac2.unified.service.port.shared.result.PageResult;
import com.rbac2.unified.service.port.user.command.CreateUserCommand;
import com.rbac2.unified.service.port.user.command.UpdateUserCommand;
import com.rbac2.unified.service.port.user.query.ListUsersQuery;
import com.rbac2.unified.service.port.user.result.UserCreatedResult;
import com.rbac2.unified.service.port.user.result.UserResult;
import com.rbac2.unified.service.shared.ManagementFailure;
import com.rbac2.unified.service.shared.SessionUser;

/** UserUseCase 的共用用例契约，由结构化和 DDD 实现分别提供。 */
public interface UserUseCase {
  /**
   * 分页查询管理范围内的用户。
   *
   * @param actor 当前操作人，必须是管理员
   * @param query 查询条件和分页信息
   * @return 按 ID 排序的一页用户
   * @throws ManagementFailure 部门不存在或超出管理范围
   */
  PageResult<UserResult> list(SessionUser actor, ListUsersQuery query);

  /**
   * 查询管理范围内的用户详情。
   *
   * @param actor 当前操作人，必须是管理员
   * @param id 用户 ID
   * @return 用户详情
   * @throws ManagementFailure 用户不存在为 NOT_FOUND，超出管理范围为 OUTSIDE_MANAGEMENT_SCOPE
   */
  UserResult get(SessionUser actor, long id);

  /**
   * 在管理范围内的部门中新增用户，密码保存为摘要。
   *
   * @param actor 当前操作人，必须是管理员；同时任免部门管理员时必须是总管理员
   * @param request 用户资料和初始密码
   * @return 新增的用户
   * @throws ManagementFailure 部门超出管理范围、无权任免部门管理员或用户名重复
   */
  UserCreatedResult create(SessionUser actor, CreateUserCommand request);

  /**
   * 部分修改用户资料、状态、所属部门和部门管理员身份。
   *
   * <p>先锁定用户行再修改，避免并发修改互相覆盖。普通资料和状态变更按原部门写入用户范围的记录，
   * 让原部门管理员能看到；跨部门调动写入全局记录。
   *
   * @param actor 当前操作人，必须是管理员；调动部门或任免部门管理员时必须是总管理员
   * @param id 用户 ID
   * @param request 要修改的字段，至少一项
   * @return 修改后的用户
   * @throws ManagementFailure 用户不存在、超出管理范围、无权调动、没有任何字段或用户名重复
   */
  UserResult update(SessionUser actor, long id, UpdateUserCommand request);
}
