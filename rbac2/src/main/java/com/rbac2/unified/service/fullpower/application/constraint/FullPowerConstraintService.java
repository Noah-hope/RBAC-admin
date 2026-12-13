package com.rbac2.unified.service.fullpower.application.constraint;

import com.rbac2.unified.service.fullpower.domain.model.AuthorizationConstraints.Page;
import com.rbac2.unified.service.fullpower.domain.model.AuthorizationRule;
import com.rbac2.unified.service.fullpower.domain.model.AuthorizationRule.Details;
import com.rbac2.unified.service.fullpower.domain.model.AuthorizationRule.Relation;
import com.rbac2.unified.service.fullpower.domain.model.AuthorizationRule.Type;
import com.rbac2.unified.service.fullpower.domain.model.ResourceStatus;
import com.rbac2.unified.service.port.constraint.ConstraintUseCase;
import com.rbac2.unified.service.port.constraint.command.SaveConstraintCommand;
import com.rbac2.unified.service.port.constraint.query.GetConstraintQuery;
import com.rbac2.unified.service.port.constraint.query.ListConstraintsQuery;
import com.rbac2.unified.service.port.constraint.result.ConstraintResult;
import com.rbac2.unified.service.port.constraint.result.ConstraintResult.Summary;
import com.rbac2.unified.service.port.shared.result.PageResult;
import com.rbac2.unified.service.shared.SessionUser;
import lombok.RequiredArgsConstructor;
import org.springframework.context.annotation.Primary;
import org.springframework.context.annotation.Profile;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** 授权约束管理的事务入口，转换共享契约并与成功操作一起提交审计。 */
@Service
@Primary
@RequiredArgsConstructor
@Profile("fullpower")
public class FullPowerConstraintService implements ConstraintUseCase {
  private static final int DEFAULT_PAGE_SIZE = 20;

  private final ConstraintCatalogService catalog;

  /** 分页读取已配置规则。 */
  @Override
  @Transactional(readOnly = true)
  public PageResult<Summary> list(SessionUser actor, ListConstraintsQuery query) {
    Page result = catalog.rules().search(actor, query.type() == null ? null : Type.valueOf(query.type().name()),
        query.relation() == null ? null : Relation.valueOf(query.relation().name()),
        query.status(), query.page(), query.pageSize());
    return catalog.toResult(result, query);
  }

  /** 返回规则详情及基数占用分页。 */
  @Override
  @Transactional(readOnly = true)
  public ConstraintResult get(SessionUser actor, GetConstraintQuery query) {
    AuthorizationRule.requireManagement(actor);
    return catalog.toResult(catalog.load(query.id()).details(), query.page(), query.pageSize());
  }

  /** 新增或更新约束配置。 */
  @Override
  @Transactional
  public ConstraintResult save(SessionUser actor, Long id, SaveConstraintCommand input) {
    AuthorizationRule.requireManagement(actor);
    AuthorizationRule draft = catalog.draft(id, input.name(), Type.valueOf(input.type().name()), Relation.valueOf(input.relation().name()),
        input.status(), input.memberIds(), input.limit(), input.dependency());
    Details saved = catalog.forSave(draft).save(actor, draft);
    return catalog.toResult(saved, 1, DEFAULT_PAGE_SIZE);
  }

  /** 校验状态变更并记录成功审计。 */
  @Override
  @Transactional
  public ConstraintResult changeStatus(SessionUser actor, long id, String status) {
    AuthorizationRule.requireManagement(actor);
    Details updated = catalog.forChange(id).changeStatus(actor, ResourceStatus.valueOf(status));
    return catalog.toResult(updated, 1, DEFAULT_PAGE_SIZE);
  }

  /** 删除配置以及对角色或权限的成员引用。 */
  @Override
  @Transactional
  public void delete(SessionUser actor, long id) {
    AuthorizationRule.requireManagement(actor);
    catalog.forChange(id).remove(actor);
  }
}
