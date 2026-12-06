package com.rbac.rbac1unified.service;

import com.rbac.rbac1unified.dto.RoleCreationReviewDTO;
import com.rbac.rbac1unified.dto.RoleDTO;
import com.rbac.rbac1unified.vo.PageVO;
import com.rbac.rbac1unified.vo.RoleCreationDetailsVO;
import com.rbac.rbac1unified.vo.RoleCreationRequestVO;

/** RoleCreationRequestService 的共用用例契约，由结构化和 DDD 实现分别提供。 */
public interface RoleCreationRequestService {
  /**
   * 提交新建角色申请。配置按新增角色的同一套规则校验。
   *
   * @param actor 当前操作人，必须是部门管理员
   * @param input 待建角色的配置
   * @return 提交后的申请
   * @throws ManagementFailure 不是部门管理员为 FORBIDDEN，配置不合法为 INVALID_REQUEST
   */
  RoleCreationRequestVO submit(SessionUser actor, RoleDTO input);

  /**
   * 分页查询新建角色申请：总管理员看全部，部门管理员只看自己提交的。
   *
   * @param actor 当前操作人，必须是管理员
   * @param status 只查该状态，可为 {@code null}
   * @param page 页码，从 1 开始
   * @param size 每页条数
   * @return 按提交时间倒序的一页申请
   */
  PageVO<RoleCreationRequestVO> list(SessionUser actor, String status, int page, int size);

  /**
   * 查询申请详情及按当前关系图预览的有效权限。
   *
   * <p>部门管理员查询他人的申请时按不存在处理，不暴露申请是否存在。有父角色已被删除时预览为 {@code null}。
   *
   * @param actor 当前操作人
   * @param id 申请 ID
   * @return 申请详情和有效权限预览
   * @throws ManagementFailure 申请不存在或不可见时为 NOT_FOUND
   */
  RoleCreationDetailsVO get(SessionUser actor, long id);

  /**
   * 审核待处理的申请。批准时按审核人提交的角色配置创建角色，配置可以与申请不同。
   *
   * @param actor 当前操作人，必须是总管理员
   * @param id 申请 ID
   * @param input 审核决定和批准时的角色配置
   * @return 审核后的申请
   * @throws ManagementFailure 申请不存在为 NOT_FOUND，已处理为 CONFLICT，角色配置不合法或名称重复
   */
  RoleCreationRequestVO review(SessionUser actor, long id, RoleCreationReviewDTO input);
}
