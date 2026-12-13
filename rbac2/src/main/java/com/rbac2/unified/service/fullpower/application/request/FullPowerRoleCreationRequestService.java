package com.rbac2.unified.service.fullpower.application.request;

import static com.rbac2.unified.service.shared.ManagementFailure.Reason.FORBIDDEN;

import com.rbac2.unified.service.fullpower.application.role.RoleCatalogService;
import com.rbac2.unified.service.fullpower.application.role.RoleViews;
import com.rbac2.unified.service.fullpower.domain.request.RoleCreationRequests;
import com.rbac2.unified.service.fullpower.domain.request.RoleRequestRepository.Parent;
import com.rbac2.unified.service.fullpower.domain.request.RoleRequestRepository.Request;
import com.rbac2.unified.service.fullpower.domain.request.RoleRequestRepository.Selection;
import com.rbac2.unified.service.fullpower.domain.request.RoleRequestRepository;
import com.rbac2.unified.service.fullpower.domain.role.RoleConfiguration.Draft;
import com.rbac2.unified.service.fullpower.domain.role.RoleHierarchy;
import com.rbac2.unified.service.fullpower.domain.role.RoleRepository.Permission;
import com.rbac2.unified.service.fullpower.domain.role.RoleRepository.Snapshot;
import com.rbac2.unified.service.fullpower.domain.role.RoleRepository;
import com.rbac2.unified.service.port.audit.gateway.OperationLogWriter.Target;
import com.rbac2.unified.service.port.audit.gateway.OperationLogWriter;
import com.rbac2.unified.service.port.request.RoleCreationRequestUseCase;
import com.rbac2.unified.service.port.request.command.ReviewRoleCreationCommand;
import com.rbac2.unified.service.port.request.query.ListRoleCreationRequestsQuery;
import com.rbac2.unified.service.port.request.result.RequestInheritedRoleResult;
import com.rbac2.unified.service.port.request.result.RoleCreationDetailsResult;
import com.rbac2.unified.service.port.request.result.RoleCreationRequestResult;
import com.rbac2.unified.service.port.role.command.ConfigureRoleCommand;
import com.rbac2.unified.service.port.role.result.EffectivePermissionResult;
import com.rbac2.unified.service.port.shared.result.PageResult;
import com.rbac2.unified.service.port.shared.result.RoleRefResult;
import com.rbac2.unified.service.shared.ManagementFailure;
import com.rbac2.unified.service.shared.SessionUser;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeSet;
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
  private final RoleRequestRepository requests;
  private final RoleRepository roles;
  private final RoleCatalogService catalog;
  private final OperationLogWriter audit;

  /** 校验拟建角色并保存申请。 */
  @Override
  @Transactional
  public RoleCreationRequestResult submit(SessionUser actor, ConfigureRoleCommand input) {
    if (!actor.departmentAdmin()) {
      throw new ManagementFailure(FORBIDDEN, "仅部门管理员提交角色创建申请。");
    }
    Snapshot snapshot = roles.snapshot();
    Request request = new RoleCreationRequests(requests).submit(actor.id(), RoleViews.draft(input), snapshot);
    log(actor, request, "提交角色创建申请");
    return view(request, snapshot);
  }

  /** 总管理员查看全部，部门管理员查看本人。 */
  @Override
  @Transactional(readOnly = true)
  public PageResult<RoleCreationRequestResult> list(SessionUser actor, ListRoleCreationRequestsQuery query) {
    actor.requireAdministrator();
    Selection selection = requests.search(actor.totalAdmin() ? null : actor.id(), query.status(), query.page(), query.size());
    Snapshot snapshot = roles.snapshot();
    return new PageResult<>(selection.items().stream().map(request -> view(request, snapshot)).toList(),
        query.page(), query.size(), selection.total());
  }

  /** 返回申请快照与按当前继承关系计算的权限。 */
  @Override
  @Transactional(readOnly = true)
  public RoleCreationDetailsResult get(SessionUser actor, long id) {
    Request request = new RoleCreationRequests(requests).visibleTo(actor, id);
    Snapshot snapshot = roles.snapshot();
    RoleCreationRequestResult result = view(request, snapshot);
    List<EffectivePermissionResult> effective = result.inheritedRoles().stream().anyMatch(parent -> !parent.exists())
        ? null : preview(request, snapshot);
    return new RoleCreationDetailsResult(result, effective);
  }

  /** 只有角色配置写入和约束校验成功后才批准申请。 */
  @Override
  @Transactional
  public RoleCreationRequestResult review(SessionUser actor, long id, ReviewRoleCreationCommand input) {
    actor.requireTotalAdmin();
    Draft draft = input.role() == null ? null : RoleViews.draft(input.role());
    Request result = new RoleCreationRequests(requests).review(actor, id, input.decision(), draft, catalog.forChange());
    log(actor, result, "审核角色创建申请");
    return view(result, roles.snapshot());
  }

  private RoleCreationRequestResult view(Request request, Snapshot snapshot) {
    List<RequestInheritedRoleResult> parents = request.parents().stream()
        .map(parent -> new RequestInheritedRoleResult(parent.id(), parent.name(), snapshot.roles().containsKey(parent.id())))
        .toList();
    return new RoleCreationRequestResult(request.id(), request.applicant(), request.applicantName(), request.name(),
        request.description(), request.permissionIds(), parents, request.status(), request.reviewer(),
        request.createdRoleId(), request.createdAt(), request.reviewedAt());
  }

  private List<EffectivePermissionResult> preview(Request request, Snapshot snapshot) {
    RoleHierarchy graph = new RoleHierarchy(snapshot);
    Map<Long, Set<Long>> inherited = graph.sources(request.parents().stream().map(Parent::id).toList(), true);
    Set<Long> ids = new TreeSet<>(inherited.keySet());
    ids.addAll(request.permissionIds());
    return ids.stream().map(id -> {
      Permission p = graph.permission(id);
      List<RoleRefResult> sources = inherited.getOrDefault(id, Set.of()).stream().sorted()
          .map(role -> new RoleRefResult(role, graph.require(role).name())).toList();
      String acquisition = !request.permissionIds().contains(id) ? "INHERITED" : sources.isEmpty() ? "DIRECT" : "BOTH";
      return new EffectivePermissionResult(id, p.applicationId(), p.name(), p.code(), p.type(), p.parentId(),
          acquisition, sources);
    }).toList();
  }

  private void log(SessionUser actor, Request request, String action) {
    String detail = "状态 " + request.status() + (request.createdRoleId() == null ? ""
        : "，实际创建角色 ID " + request.createdRoleId());
    audit.recordGlobal(actor, action, detail, new Target("ROLE_REQUEST", request.id(), request.name()));
  }
}
