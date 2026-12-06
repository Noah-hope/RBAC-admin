package com.rbac.rbac1unified.service;

import com.rbac.rbac1unified.dto.UserCreateDTO;
import com.rbac.rbac1unified.dto.UserUpdateDTO;
import com.rbac.rbac1unified.vo.PageVO;
import com.rbac.rbac1unified.vo.UserCreatedVO;
import com.rbac.rbac1unified.vo.UserVO;

/** UserService 的共用用例契约，由结构化和 DDD 实现分别提供。 */
public interface UserService {
  /**
   * 分页查询管理范围内的用户。
   *
   * @param actor 当前操作人，必须是管理员
   * @param departmentId 只查该部门及其下级部门，可为 {@code null}
   * @param keyword 匹配姓名或用户名，空串表示不过滤
   * @param includeDepartmentName 关键字是否也匹配部门名称
   * @param page 页码，从 1 开始
   * @param pageSize 每页条数
   * @return 按 ID 排序的一页用户
   * @throws ManagementFailure 部门不存在或超出管理范围
   */
  PageVO<UserVO> list(
      SessionUser actor,
      Long departmentId,
      String keyword,
      boolean includeDepartmentName,
      int page,
      int pageSize);

  /**
   * 查询管理范围内的用户详情。
   *
   * @param actor 当前操作人，必须是管理员
   * @param id 用户 ID
   * @return 用户详情
   * @throws ManagementFailure 用户不存在为 NOT_FOUND，超出管理范围为 OUTSIDE_MANAGEMENT_SCOPE
   */
  UserVO get(SessionUser actor, long id);

  /**
   * 在管理范围内的部门中新增用户，密码保存为摘要。
   *
   * @param actor 当前操作人，必须是管理员；同时任免部门管理员时必须是总管理员
   * @param request 用户资料和初始密码
   * @return 新增的用户
   * @throws ManagementFailure 部门超出管理范围、无权任免部门管理员或用户名重复
   */
  UserCreatedVO create(SessionUser actor, UserCreateDTO request);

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
  UserVO update(SessionUser actor, long id, UserUpdateDTO request);
}
