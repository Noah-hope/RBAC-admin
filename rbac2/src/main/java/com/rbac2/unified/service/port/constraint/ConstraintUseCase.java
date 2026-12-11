package com.rbac2.unified.service.port.constraint;

import com.rbac2.unified.service.port.constraint.command.SaveConstraintCommand;
import com.rbac2.unified.service.port.constraint.query.GetConstraintQuery;
import com.rbac2.unified.service.port.constraint.query.ListConstraintsQuery;
import com.rbac2.unified.service.port.constraint.result.ConstraintResult;
import com.rbac2.unified.service.port.shared.result.PageResult;
import com.rbac2.unified.service.shared.SessionUser;

/** 定义授权约束的查询、配置、启停及删除用例。 */
public interface ConstraintUseCase {
  /**
   * 分页列出符合筛选条件的约束。
   *
   * @param actor 当前操作人
   * @param query 筛选和分页条件
   * @return 约束摘要列表
   */
  PageResult<ConstraintResult.Summary> list(SessionUser actor, ListConstraintsQuery query);

  /**
   * 查询约束的配置详情。
   *
   * @param actor 当前操作人
   * @param query 目标约束标识
   * @return 约束详情
   */
  ConstraintResult get(SessionUser actor, GetConstraintQuery query);

  /**
   * 新建约束或替换现有配置。
   *
   * @param actor 当前操作人
   * @param id 约束 ID，为空时新建
   * @param input 约束类型、作用关系和成员配置
   * @return 保存后的约束
   */
  ConstraintResult save(SessionUser actor, Long id, SaveConstraintCommand input);

  /**
   * 启用或停用约束；启用前校验现有授权。
   *
   * @param actor 当前操作人
   * @param id 约束 ID
   * @param status 目标状态
   * @return 变更后的约束
   */
  ConstraintResult changeStatus(SessionUser actor, long id, String status);

  /**
   * 删除指定约束。
   *
   * @param actor 当前操作人
   * @param id 约束 ID
   */
  void delete(SessionUser actor, long id);
}
