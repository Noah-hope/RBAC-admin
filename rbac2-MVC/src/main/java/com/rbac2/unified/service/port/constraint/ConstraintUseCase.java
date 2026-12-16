package com.rbac2.unified.service.port.constraint;

import com.rbac2.unified.service.port.common.PageResult;
import com.rbac2.unified.service.port.common.ResourceStatus;
import com.rbac2.unified.service.port.constraint.command.ConfigureConstraintCommand;
import com.rbac2.unified.service.port.constraint.query.ListConstraintsQuery;
import com.rbac2.unified.service.port.constraint.result.ConstraintResult;

/** RBAC2 授权约束管理（UR / RP）；规则策略按开闭原则扩展。 */
public interface ConstraintUseCase {

  /** 按关键字、作用关系、类型和状态分页查询规则。 */
  PageResult<ConstraintResult> listConstraints(ListConstraintsQuery query);

  /** 新增规则默认启用，保存前须校验存量授权无违规。 */
  ConstraintResult createConstraint(ConfigureConstraintCommand command);

  /** 查询规则详情；基数规则附带占用量（总数含范围外用户，明细不泄漏越界身份）。 */
  ConstraintResult getConstraint(Long constraintId);

  /** 已启用规则修改后若导致违规，保留原配置并提示违反的规则。 */
  ConstraintResult updateConstraint(Long constraintId, ConfigureConstraintCommand command);

  /** 仅允许删除已停用的规则，启用中的规则须先停用。 */
  void deleteConstraint(Long constraintId);

  /** 启用前校验受影响的用户与角色，存在违规时拒绝启用。 */
  ConstraintResult changeConstraintStatus(Long constraintId, ResourceStatus status);
}
