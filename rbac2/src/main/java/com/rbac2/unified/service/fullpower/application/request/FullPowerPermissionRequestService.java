package com.rbac2.unified.service.fullpower.application.request;

import com.rbac2.unified.service.fullpower.application.role.RoleCatalogService;
import com.rbac2.unified.service.fullpower.domain.model.PermissionRequest;
import com.rbac2.unified.service.fullpower.domain.model.PermissionRequest.Review;
import com.rbac2.unified.service.fullpower.domain.model.ReviewDecision;
import com.rbac2.unified.service.port.request.PermissionRequestUseCase;
import com.rbac2.unified.service.port.request.command.ReviewPermissionRequestCommand;
import com.rbac2.unified.service.port.request.command.SubmitPermissionRequestCommand;
import com.rbac2.unified.service.port.request.query.ListPermissionRequestsQuery;
import com.rbac2.unified.service.port.request.result.PermissionRequestResult;
import com.rbac2.unified.service.port.request.result.RequestablePermissionsResult;
import com.rbac2.unified.service.port.shared.result.PageResult;
import com.rbac2.unified.service.shared.SessionUser;
import lombok.RequiredArgsConstructor;
import org.springframework.context.annotation.Primary;
import org.springframework.context.annotation.Profile;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** 权限申请目录、本人操作和审核事务的独立入口。 */
@Service
@Primary
@Profile("fullpower")
@RequiredArgsConstructor
public class FullPowerPermissionRequestService implements PermissionRequestUseCase {
  private final PermissionRequestCatalogService catalog;
  private final RoleCatalogService roles;

  /** 按应用、菜单列出实际可以申请的权限。 */
  @Override
  @Transactional(readOnly = true)
  public RequestablePermissionsResult requestable(SessionUser actor) {
    return catalog.toResult(PermissionRequest.available(actor, catalog.dependencies()));
  }

  /** 检查菜单、重复申请及管理职责后登记。 */
  @Override
  @Transactional
  public PermissionRequestResult submit(SessionUser actor, SubmitPermissionRequestCommand input) {
    return catalog.toResult(catalog.draft(actor.id(), input.getPermissionId(), input.getReason()).submit(actor), null);
  }

  /** 按本人或审核范围分页查询。 */
  @Override
  @Transactional(readOnly = true)
  public PageResult<PermissionRequestResult> list(SessionUser actor, ListPermissionRequestsQuery query) {
    return catalog.toResult(PermissionRequest.list(actor, query.mode(), query.status(), query.page(), query.size(),
        catalog.dependencies()), query);
  }

  /** 有权审核的管理员可查看批准角色及额外权限。 */
  @Override
  @Transactional(readOnly = true)
  public PermissionRequestResult get(SessionUser actor, long id) {
    Review review = catalog.load(id).details(actor);
    return catalog.toResult(review.details(), roles.toOptions(review));
  }

  /** 申请人可撤回尚待审核的申请。 */
  @Override
  @Transactional
  public PermissionRequestResult withdraw(SessionUser actor, long id) {
    return catalog.toResult(catalog.load(id).withdraw(actor), null);
  }

  /** 批准角色通过约束检查后才写审核结果，冲突时回滚角色关联及签名。 */
  @Override
  @Transactional
  public PermissionRequestResult review(SessionUser actor, long id, ReviewPermissionRequestCommand input) {
    return catalog.toResult(catalog.forReview(id).review(actor, ReviewDecision.valueOf(input.decision()), input.roleId()), null);
  }
}
