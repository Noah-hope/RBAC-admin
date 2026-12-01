package com.rbac.rbac1unified.service;

import com.rbac.rbac1unified.dto.RoleDTO;
import com.rbac.rbac1unified.vo.PageVO;
import com.rbac.rbac1unified.vo.RoleDetailsVO;
import com.rbac.rbac1unified.vo.RoleSummaryVO;

/** RoleService 的共用用例契约，由结构化和 DDD 实现分别提供。 */
public interface RoleService {
  /**
   * 分页查询角色。部门管理员只能查询业务角色。
   *
   * @param actor 当前操作人，必须是管理员
   * @param page 页码，从 1 开始
   * @param pageSize 每页条数
   * @param keyword 匹配角色名称，空串表示不过滤
   * @param roleType 只查该类型的角色，可为 {@code null}
   * @return 按 ID 排序的一页角色摘要
   * @throws ManagementFailure 部门管理员查询管理角色时为 FORBIDDEN
   */
  PageVO<RoleSummaryVO> list(
      SessionUser actor, int page, int pageSize, String keyword, String roleType);

  /**
   * 查询角色详情。部门管理员只能查询业务角色。
   *
   * @param actor 当前操作人，必须是管理员
   * @param roleId 角色 ID
   * @return 角色详情
   * @throws ManagementFailure 角色不存在为 NOT_FOUND，部门管理员查询管理角色为 FORBIDDEN
   */
  RoleDetailsVO get(SessionUser actor, long roleId);

  /**
   * 新增业务角色。
   *
   * @param actor 当前操作人，必须是总管理员
   * @param input 角色名称、说明、直接权限和继承的角色
   * @return 新增的角色详情
   * @throws ManagementFailure 配置不合法为 INVALID_REQUEST，名称重复为 DUPLICATE
   */
  RoleDetailsVO create(SessionUser actor, RoleDTO input);

  /**
   * 整体替换业务角色的名称、说明、直接权限和继承关系。
   *
   * <p>修改会影响全部后代角色，因此先在关系图上校验自身及后代的最终配置，通过后才只增删变化的关联；
   * 最后同步受影响用户的待审核权限申请。
   *
   * @param actor 当前操作人，必须是总管理员
   * @param roleId 角色 ID
   * @param input 新的完整配置
   * @return 修改后的角色详情
   * @throws ManagementFailure 角色不存在为 NOT_FOUND，管理角色为 FORBIDDEN，配置不合法为 INVALID_REQUEST，
   *     名称重复为 DUPLICATE
   */
  RoleDetailsVO update(SessionUser actor, long roleId, RoleDTO input);

  /**
   * 删除业务角色。仍有用户关联或仍处于继承关系中的角色不能删除。
   *
   * @param actor 当前操作人，必须是总管理员
   * @param roleId 角色 ID
   * @throws ManagementFailure 角色不存在为 NOT_FOUND，管理角色为 FORBIDDEN，仍有关联为 CONFLICT
   */
  void delete(SessionUser actor, long roleId);
}
