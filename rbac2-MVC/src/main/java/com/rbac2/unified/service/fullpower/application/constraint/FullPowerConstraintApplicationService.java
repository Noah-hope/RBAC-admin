package com.rbac2.unified.service.fullpower.application.constraint;

import com.rbac2.unified.service.fullpower.domain.model.AuthorizationRule;
import com.rbac2.unified.service.port.common.PageResult;
import com.rbac2.unified.service.port.common.ResourceStatus;
import com.rbac2.unified.service.port.constraint.ConstraintUseCase;
import com.rbac2.unified.service.port.constraint.command.ConfigureConstraintCommand;
import com.rbac2.unified.service.port.constraint.query.ListConstraintsQuery;
import com.rbac2.unified.service.port.constraint.result.ConstraintResult;
import lombok.RequiredArgsConstructor;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** 授权规则用例的事务入口。 */
@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
@ConditionalOnProperty(name = "app.backend-strategy", havingValue = "fullpower")
public class FullPowerConstraintApplicationService implements ConstraintUseCase {

  private final ConstraintCatalogService catalog;

  /** 按规则名称、关系、类型和状态分页。 */
  @Override
  public PageResult<ConstraintResult> listConstraints(ListConstraintsQuery query) {
    return catalog.listConstraints(query);
  }

  /** 查询规则详情。 */
  @Override
  public ConstraintResult getConstraint(Long constraintId) {
    return catalog.getConstraint(constraintId);
  }

  /** 新规则默认启用，在事务提交前校验存量授权。 */
  @Override
  @Transactional
  public ConstraintResult createConstraint(ConfigureConstraintCommand command) {
    return catalog.toResult(catalog.createConstraint(command));
  }

  /** 完整替换规则配置，保留标识与启停状态。 */
  @Override
  @Transactional
  public ConstraintResult updateConstraint(Long constraintId, ConfigureConstraintCommand command) {
    AuthorizationRule rule = catalog.load(constraintId);
    return catalog.toResult(rule.update(catalog.configuration(command)));
  }

  /** 启用前校验现有授权。 */
  @Override
  @Transactional
  public ConstraintResult changeConstraintStatus(Long constraintId, ResourceStatus status) {
    return catalog.toResult(catalog.load(constraintId).changeStatus(status));
  }

  /** 仅允许删除已停用的规则。 */
  @Override
  @Transactional
  public void deleteConstraint(Long constraintId) {
    catalog.load(constraintId).delete();
  }
}
