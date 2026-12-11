package com.rbac2.unified.service.port.constraint;

import com.rbac2.unified.service.port.constraint.ConstraintType.Relation;
import com.rbac2.unified.service.port.constraint.ConstraintType.Type;
import com.rbac2.unified.service.port.constraint.command.SaveConstraintCommand;
import com.rbac2.unified.service.port.constraint.query.GetConstraintQuery;
import com.rbac2.unified.service.port.constraint.query.ListConstraintsQuery;
import com.rbac2.unified.service.port.constraint.result.ConstraintResult;
import com.rbac2.unified.service.port.shared.result.PageResult;
import com.rbac2.unified.service.shared.SessionUser;

/** 授权约束管理的接口适配端口。 */
public interface ConstraintUseCase {
  PageResult<ConstraintResult.Summary> list(SessionUser actor, ListConstraintsQuery query);

  ConstraintResult get(SessionUser actor, GetConstraintQuery query);

  ConstraintResult save(SessionUser actor, Long id, SaveConstraintCommand input);

  ConstraintResult changeStatus(SessionUser actor, long id, String status);

  void delete(SessionUser actor, long id);
}
