package com.rbac.rbac1unified.service;

import com.rbac.rbac1unified.vo.OperationLogVO;
import com.rbac.rbac1unified.vo.PageVO;

/** OperationLogQueryService 的共用用例契约，由结构化和 DDD 实现分别提供。 */
public interface OperationLogQueryService {
  /**
   * 分页查询操作记录。
   *
   * <p>部门管理员只能看到范围为 USER_SCOPE 且对象在事件发生时属于其管理部门的记录，
   * 并且每条记录只显示这些可见对象的名称。
   *
   * @param actor 当前操作人
   * @param page 页码，从 1 开始
   * @param pageSize 每页条数
   * @param keyword 匹配操作人、动作、详情或对象名称，空串表示不过滤
   * @return 按发生时间倒序的一页记录
   */
  PageVO<OperationLogVO> list(SessionUser actor, int page, int pageSize, String keyword);
}
