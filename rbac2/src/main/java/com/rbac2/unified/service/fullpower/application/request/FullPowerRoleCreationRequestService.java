package com.rbac2.unified.service.fullpower.application.request;

import com.rbac2.unified.service.fullpower.domain.model.ReviewDecision;
import com.rbac2.unified.service.fullpower.domain.model.RoleConfiguration;
import com.rbac2.unified.service.fullpower.domain.model.RoleCreationRequest;
import com.rbac2.unified.service.port.request.RoleCreationRequestUseCase;
import com.rbac2.unified.service.port.request.command.ReviewRoleCreationCommand;
import com.rbac2.unified.service.port.request.query.ListRoleCreationRequestsQuery;
import com.rbac2.unified.service.port.request.result.RoleCreationDetailsResult;
import com.rbac2.unified.service.port.request.result.RoleCreationRequestResult;
import com.rbac2.unified.service.port.role.command.ConfigureRoleCommand;
import com.rbac2.unified.service.port.shared.result.PageResult;
import com.rbac2.unified.service.shared.SessionUser;
import lombok.RequiredArgsConstructor;
import org.springframework.context.annotation.Primary;
import org.springframework.context.annotation.Profile;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** 独立处理新建角色申请，批准复用 FullPower 角色配置事务。 */
@Service
@Primary
@Profile("fullpower")
@RequiredArgsConstructor
public class FullPowerRoleCreationRequestService implements RoleCreationRequestUseCase {
  private final RoleRequestCatalogService catalog;

  /** 校验拟建角色并保存申请。 */
  @Override
  @Transactional
  public RoleCreationRequestResult submit(SessionUser actor, ConfigureRoleCommand input) {
    return catalog.toResult(catalog.draft(actor, new RoleConfiguration(input.getName(), input.getDescription(),
        input.getPermissionIds(), input.getInheritedRoleIds())).submit(actor));
  }

  /** 总管理员查看全部，部门管理员查看本人。 */
  @Override
  @Transactional(readOnly = true)
  public PageResult<RoleCreationRequestResult> list(SessionUser actor, ListRoleCreationRequestsQuery query) {
    return catalog.toResult(RoleCreationRequest.list(actor, query.status(), query.page(), query.size(),
        catalog.dependencies()), query);
  }

  /** 返回申请快照与按当前继承关系计算的权限。 */
  @Override
  @Transactional(readOnly = true)
  public RoleCreationDetailsResult get(SessionUser actor, long id) {
    return catalog.toResult(catalog.load(id).details(actor));
  }

  /** 只有角色配置写入和约束校验成功后才批准申请。 */
  @Override
  @Transactional
  public RoleCreationRequestResult review(SessionUser actor, long id, ReviewRoleCreationCommand input) {
    RoleCreationRequest.requireManagement(actor);
    ConfigureRoleCommand role = input.role();
    RoleConfiguration draft = role == null ? null : new RoleConfiguration(role.getName(), role.getDescription(),
        role.getPermissionIds(), role.getInheritedRoleIds());
    return catalog.toResult(catalog.forReview(id).review(actor, ReviewDecision.valueOf(input.decision()), draft));
  }
}
