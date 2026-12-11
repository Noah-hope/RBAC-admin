package com.rbac2.unified.service.fullpower.application.request;

import com.rbac2.unified.service.fullpower.application.constraint.AuthorizationConstraintChecks;
import com.rbac2.unified.service.fullpower.application.department.DepartmentCatalogService;
import com.rbac2.unified.service.fullpower.application.role.RoleViews;
import com.rbac2.unified.service.fullpower.domain.request.PendingPermissionRequests;
import com.rbac2.unified.service.fullpower.domain.request.PermissionRequestPolicy;
import com.rbac2.unified.service.fullpower.domain.request.PermissionRequestPolicy.Candidate;
import com.rbac2.unified.service.fullpower.domain.request.PermissionRequestRepository;
import com.rbac2.unified.service.fullpower.domain.request.PermissionRequestRepository.Applicant;
import com.rbac2.unified.service.fullpower.domain.request.PermissionRequestRepository.Request;
import com.rbac2.unified.service.fullpower.domain.request.PermissionRequestRepository.Selection;
import com.rbac2.unified.service.fullpower.domain.role.RoleHierarchy;
import com.rbac2.unified.service.fullpower.domain.role.RoleRepository;
import com.rbac2.unified.service.fullpower.domain.role.RoleRepository.Permission;
import com.rbac2.unified.service.fullpower.domain.role.RoleRepository.Snapshot;
import com.rbac2.unified.service.port.audit.gateway.OperationLogWriter;
import com.rbac2.unified.service.port.audit.gateway.OperationLogWriter.Target;
import com.rbac2.unified.service.port.request.PermissionRequestUseCase;
import com.rbac2.unified.service.port.request.command.ReviewPermissionRequestCommand;
import com.rbac2.unified.service.port.request.command.SubmitPermissionRequestCommand;
import com.rbac2.unified.service.port.request.query.ListPermissionRequestsQuery;
import com.rbac2.unified.service.port.request.result.ApprovalOptionResult;
import com.rbac2.unified.service.port.request.result.PermissionRequestResult;
import com.rbac2.unified.service.port.request.result.PermissionSummaryResult;
import com.rbac2.unified.service.port.request.result.RequestApplicationResult;
import com.rbac2.unified.service.port.request.result.RequestGroupResult;
import com.rbac2.unified.service.port.request.result.RequestablePermissionsResult;
import com.rbac2.unified.service.port.shared.result.PageResult;
import com.rbac2.unified.service.shared.ManagementFailure;
import com.rbac2.unified.service.shared.SessionUser;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.Objects;
import lombok.RequiredArgsConstructor;
import org.springframework.context.annotation.Primary;
import org.springframework.context.annotation.Profile;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import static com.rbac2.unified.service.fullpower.domain.request.RequestWorkflow.APPROVED;
import static com.rbac2.unified.service.fullpower.domain.request.RequestWorkflow.REJECTED;
import static com.rbac2.unified.service.fullpower.domain.request.RequestWorkflow.SATISFIED;
import static com.rbac2.unified.service.fullpower.domain.request.RequestWorkflow.WITHDRAWN;
import static com.rbac2.unified.service.fullpower.domain.request.RequestWorkflow.requirePending;
import static com.rbac2.unified.service.shared.ManagementFailure.Reason.NOT_FOUND;

/** 权限申请目录、本人操作和审核事务的独立入口。 */
@Service
@Primary
@Profile("fullpower")
@RequiredArgsConstructor
public class FullPowerPermissionRequestService implements PermissionRequestUseCase {
  private final PermissionRequestRepository requests;
  private final PendingPermissionRequests permissions;
  private final RoleRepository roles;
  private final DepartmentCatalogService departments;
  private final AuthorizationConstraintChecks constraints;
  private final FullPowerPermissionRequestSettlement settlement;
  private final OperationLogWriter audit;

  /** 按应用、菜单列出实际可以申请的权限。 */
  @Override
  @Transactional(readOnly = true)
  public RequestablePermissionsResult requestable(SessionUser actor) {
    Set<Long> owned = owned(actor.id());
    List<Permission> available = roles.snapshot().permissions().values().stream()
        .filter(Permission::available).filter(item -> PermissionRequestPolicy.eligible(admin(actor), item))
        .sorted(Comparator.comparingLong(Permission::id)).toList();
    return new RequestablePermissionsResult(requests.applications().stream().map(app -> {
      List<Permission> entries = available.stream().filter(item -> item.applicationId() == app.id()).toList();
      List<RequestGroupResult> groups = entries.stream().filter(item -> item.parentId() == null)
          .map(menu -> availableGroup(menu, entries, owned)).filter(group -> !group.permissions().isEmpty()).toList();
      return new RequestApplicationResult(app.id(), app.name(), app.code(), groups);
    }).toList());
  }

  /** 检查菜单、重复申请及管理职责后登记。 */
  @Override
  @Transactional
  public PermissionRequestResult submit(SessionUser actor, SubmitPermissionRequestCommand input) {
    Snapshot graph = roles.snapshot();
    Permission target = permission(graph, input.getPermissionId());
    PermissionRequestPolicy.requireSubmittable(admin(actor), target, owned(actor.id()),
        requests.pendingExists(actor.id(), target.id()));
    Request request = requests.submit(actor.id(), target.id(), input.getReason().strip());
    record(actor, request, "提交权限申请");
    return view(request, applicant(request), target, null);
  }

  /** 按本人或审核范围分页查询。 */
  @Override
  @Transactional(readOnly = true)
  public PageResult<PermissionRequestResult> list(SessionUser actor, ListPermissionRequestsQuery query) {
    boolean review = "REVIEW".equals(query.mode());
    Set<Long> scope = review ? reviewScope(actor) : null;
    Selection selected = requests.search(review ? null : actor.id(), scope, query.status(), query.page(), query.size());
    Map<Long, Applicant> applicants = requests.applicants(selected.items().stream().map(Request::applicant).distinct().toList());
    Snapshot graph = roles.snapshot();
    return new PageResult<>(selected.items().stream().map(request -> view(request,
        applicants.get(request.applicant()), permission(graph, request.permission()), null)).toList(),
        query.page(), query.size(), selected.total());
  }

  /** 有权审核的管理员可查看批准角色及额外权限。 */
  @Override
  @Transactional(readOnly = true)
  public PermissionRequestResult get(SessionUser actor, long id) {
    Request request = require(id);
    Applicant applicant = applicant(request);
    boolean reviewer = mayReview(actor, applicant);
    if (request.applicant() != actor.id() && !reviewer) {
      throw missing();
    }
    Snapshot snapshot = roles.snapshot();
    Permission target = permission(snapshot, request.permission());
    List<ApprovalOptionResult> options = null;
    if (reviewer) {
      RoleHierarchy graph = new RoleHierarchy(snapshot);
      RoleViews views = new RoleViews(roles, graph);
      options = PermissionRequestPolicy.candidates(snapshot.roles().values(), graph, target, owned(request.applicant()))
          .stream().map(candidate -> new ApprovalOptionResult(views.details(candidate.role()),
              candidate.extra().isEmpty(), candidate.extra())).toList();
    }
    return view(request, applicant, target, options);
  }

  /** 申请人可撤回尚待审核的申请。 */
  @Override
  @Transactional
  public PermissionRequestResult withdraw(SessionUser actor, long id) {
    Request request = require(id);
    if (actor.id() != request.applicant()) {
      throw missing();
    }
    requirePending(request.status());
    Request updated = requests.finish(id, WITHDRAWN, null, null);
    record(actor, updated, "撤回权限申请");
    return view(updated, applicant(updated), permission(roles.snapshot(), updated.permission()), null);
  }

  /** 批准角色通过约束检查后才写审核结果，冲突时回滚角色关联及签名。 */
  @Override
  @Transactional
  public PermissionRequestResult review(SessionUser actor, long id, ReviewPermissionRequestCommand input) {
    constraints.lockChanges();
    Request request = require(id);
    Applicant applicant = applicant(request);
    if (!mayReview(actor, applicant)) {
      throw missing();
    }
    requirePending(request.status());
    Set<Long> owned = owned(request.applicant());
    Snapshot snapshot = roles.snapshot();
    Permission target = permission(snapshot, request.permission());
    if (owned.contains(target.id())) {
      return view(requests.finish(id, SATISFIED, null, null), applicant, target, null);
    }
    Long approvedRole = null;
    if ("APPROVE".equals(input.decision())) {
      List<Candidate> candidates = PermissionRequestPolicy.candidates(snapshot.roles().values(),
          new RoleHierarchy(snapshot), target, owned);
      PermissionRequestPolicy.requireSelectable(input.roleId(), candidates);
      requests.assignRole(request.applicant(), input.roleId());
      constraints.validateAssignments(reviewScope(actor));
      approvedRole = input.roleId();
    }
    Request updated = requests.finish(id, approvedRole == null ? REJECTED : APPROVED, actor.id(), approvedRole);
    record(actor, updated, "审核权限申请");
    settlement.settle(List.of(request.applicant()));
    return view(updated, applicant, target, null);
  }

  private RequestGroupResult availableGroup(Permission menu, List<Permission> entries, Set<Long> owned) {
    List<PermissionSummaryResult> permissions = owned.contains(menu.id())
        ? entries.stream().filter(item -> Objects.equals(menu.id(), item.parentId()) && !owned.contains(item.id()))
            .map(this::summary).toList()
        : List.of(summary(menu));
    return new RequestGroupResult(summary(menu), permissions);
  }

  private Set<Long> owned(long userId) {
    return permissions.effectivePermissions(List.of(userId)).getOrDefault(userId, Set.of());
  }

  private Request require(long id) {
    return requests.find(id).orElseThrow(this::missing);
  }

  private Applicant applicant(Request request) {
    return requests.applicants(List.of(request.applicant())).get(request.applicant());
  }

  private boolean mayReview(SessionUser actor, Applicant applicant) {
    return total(actor) || "DEPARTMENT_ADMIN".equals(actor.managementRole()) && applicant.departmentId() != null
        && reviewScope(actor).contains(applicant.departmentId());
  }

  private Set<Long> reviewScope(SessionUser actor) {
    return total(actor) ? null : departments.directory().managedDepartmentIds(actor);
  }

  private boolean total(SessionUser actor) {
    return "TOTAL_ADMIN".equals(actor.managementRole());
  }

  private boolean admin(SessionUser actor) {
    return total(actor) || "DEPARTMENT_ADMIN".equals(actor.managementRole());
  }

  private Permission permission(Snapshot graph, long id) {
    Permission permission = graph.permissions().get(id);
    if (permission == null) {
      throw new ManagementFailure(NOT_FOUND, "权限不存在。");
    }
    return permission;
  }

  private ManagementFailure missing() {
    return new ManagementFailure(NOT_FOUND, "申请不存在。");
  }

  private PermissionSummaryResult summary(Permission permission) {
    return new PermissionSummaryResult(permission.id(), permission.applicationId(), permission.name(),
        permission.code(), permission.type(), permission.parentId());
  }

  private PermissionRequestResult view(Request request, Applicant applicant, Permission permission,
                                       List<ApprovalOptionResult> candidates) {
    return new PermissionRequestResult(request.id(), request.applicant(), applicant.name(), applicant.departmentId(),
        summary(permission), request.reason(), request.status(), request.reviewer(), request.approvedRole(),
        request.createdAt(), request.reviewedAt(), candidates);
  }

  private void record(SessionUser actor, Request request, String action) {
    audit.recordGlobal(actor, action, "权限ID " + request.permission() + "，状态 " + request.status(),
        new Target("PERMISSION_REQ", request.id(), "权限申请#" + request.id()));
  }
}
