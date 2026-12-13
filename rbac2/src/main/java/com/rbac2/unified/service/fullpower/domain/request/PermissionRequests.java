package com.rbac2.unified.service.fullpower.domain.request;

import static com.rbac2.unified.service.fullpower.domain.request.RequestWorkflow.APPROVED;
import static com.rbac2.unified.service.fullpower.domain.request.RequestWorkflow.REJECTED;
import static com.rbac2.unified.service.fullpower.domain.request.RequestWorkflow.SATISFIED;
import static com.rbac2.unified.service.fullpower.domain.request.RequestWorkflow.WITHDRAWN;
import static com.rbac2.unified.service.fullpower.domain.request.RequestWorkflow.requirePending;
import static com.rbac2.unified.service.shared.ManagementFailure.Reason.NOT_FOUND;

import com.rbac2.unified.service.fullpower.domain.constraint.AuthorizationChanges;
import com.rbac2.unified.service.fullpower.domain.department.DepartmentDirectory;
import com.rbac2.unified.service.fullpower.domain.permission.PendingPermissionRequests;
import com.rbac2.unified.service.fullpower.domain.permission.PermissionSettlement;
import com.rbac2.unified.service.fullpower.domain.request.PermissionRequestPolicy.Candidate;
import com.rbac2.unified.service.fullpower.domain.request.PermissionRequestRepository.Applicant;
import com.rbac2.unified.service.fullpower.domain.request.PermissionRequestRepository.Request;
import com.rbac2.unified.service.fullpower.domain.request.PermissionRequestRepository.Selection;
import com.rbac2.unified.service.fullpower.domain.role.RoleHierarchy;
import com.rbac2.unified.service.fullpower.domain.role.RoleRepository.Permission;
import com.rbac2.unified.service.fullpower.domain.role.RoleRepository.Snapshot;
import com.rbac2.unified.service.fullpower.domain.role.RoleRepository;
import com.rbac2.unified.service.port.audit.gateway.OperationLogWriter.Target;
import com.rbac2.unified.service.port.audit.gateway.OperationLogWriter;
import com.rbac2.unified.service.shared.ManagementFailure;
import com.rbac2.unified.service.shared.SessionUser;
import java.util.Comparator;
import java.util.List;
import java.util.Objects;
import java.util.Set;
import lombok.RequiredArgsConstructor;

/** 按当前申请人或审核人的范围处理申请、候选角色和实际授权。 */
@RequiredArgsConstructor
public final class PermissionRequests {
  private final SessionUser actor;
  private final PermissionRequestRepository requests;
  private final PendingPermissionRequests permissions;
  private final RoleRepository roles;
  private final DepartmentDirectory departments;
  private final AuthorizationChanges constraints;
  private final OperationLogWriter audit;

  /** 用于展示的申请和同一次查询得到的申请人、目标权限。 */
  public record Details(Request request, Applicant applicant, Permission target) {}

  /** 仅审核人可见候选角色，角色来源按该次审核快照计算。 */
  public record Review(Details details, RoleHierarchy graph, List<Candidate> candidates) {}

  /** 同一菜单下可申请的项目。 */
  public record Group(Permission menu, List<Permission> choices) {}

  /** 尚未获得菜单时只能先申请菜单，已获得后才能申请其按钮。 */
  public List<Group> available() {
    Set<Long> owned = owned(actor.id());
    List<Permission> available = roles.snapshot().permissions().values().stream()
        .filter(Permission::available).filter(item -> PermissionRequestPolicy.eligible(actor.administrator(), item))
        .sorted(Comparator.comparingLong(Permission::id)).toList();
    return available.stream().filter(menu -> menu.parentId() == null).map(menu -> {
      List<Permission> choices = owned.contains(menu.id())
          ? available.stream().filter(item -> item.applicationId() == menu.applicationId() && Objects.equals(menu.id(), item.parentId())
              && !owned.contains(item.id())).toList()
          : List.of(menu);
      return new Group(menu, choices);
    }).filter(group -> !group.choices().isEmpty()).toList();
  }

  /** 校验申请资格和重复申请。 */
  public Details submit(long permissionId, String reason) {
    Permission target = permission(roles.snapshot(), permissionId);
    PermissionRequestPolicy.requireSubmittable(actor.administrator(), target, owned(actor.id()),
        requests.pendingExists(actor.id(), target.id()));
    Request request = requests.submit(actor.id(), target.id(), reason.strip());
    record(request, "提交权限申请");
    return new Details(request, applicant(request), target);
  }

  /** 本人列表只按本人筛选，审核列表必须应用对应部门范围。 */
  public Selection list(boolean review, String status, int page, int size) {
    return requests.search(review ? null : actor.id(), review ? reviewScope() : null, status, page, size);
  }

  /** 详情与批准共用候选角色策略，非审核人不返回候选角色。 */
  public Review details(long id) {
    Request request = require(id);
    Applicant applicant = applicant(request);
    boolean reviewer = actor.totalAdmin() || reviewScope(applicant).contains(applicant.departmentId());
    if (request.applicant() != actor.id() && !reviewer) {
      throw missing();
    }
    Snapshot snapshot = roles.snapshot();
    RoleHierarchy graph = new RoleHierarchy(snapshot);
    Permission target = permission(snapshot, request.permission());
    List<Candidate> candidates = reviewer ? PermissionRequestPolicy.candidates(snapshot.roles().values(),
        graph, target, owned(request.applicant())) : null;
    return new Review(new Details(request, applicant, target), graph, candidates);
  }

  /** 只有本人可以撤回待审核申请。 */
  public Details withdraw(long id) {
    Request request = require(id);
    if (actor.id() != request.applicant()) {
      throw missing();
    }
    requirePending(request.status());
    Request updated = requests.finish(id, WITHDRAWN, null, null);
    record(updated, "撤回权限申请");
    return new Details(updated, applicant(updated), permission(roles.snapshot(), updated.permission()));
  }

  /** 锁定后重算候选角色，授权和约束通过后才写入审核结果。 */
  public Details review(long id, String decision, Long roleId) {
    constraints.lockChanges();
    Request request = require(id);
    Applicant applicant = applicant(request);
    Set<Long> scope = actor.totalAdmin() ? null : reviewScope(applicant);
    if (scope != null && !scope.contains(applicant.departmentId())) {
      throw missing();
    }
    requirePending(request.status());
    Set<Long> owned = owned(request.applicant());
    Snapshot snapshot = roles.snapshot();
    Permission target = permission(snapshot, request.permission());
    if (owned.contains(target.id())) {
      return new Details(requests.finish(id, SATISFIED, null, null), applicant, target);
    }
    Long approvedRole = null;
    if ("APPROVE".equals(decision)) {
      List<Candidate> candidates = PermissionRequestPolicy.candidates(snapshot.roles().values(),
          new RoleHierarchy(snapshot), target, owned);
      PermissionRequestPolicy.requireSelectable(roleId, candidates);
      requests.assignRole(request.applicant(), roleId);
      constraints.validateAssignments(scope);
      approvedRole = roleId;
    }
    Request updated = requests.finish(id, approvedRole == null ? REJECTED : APPROVED, actor.id(), approvedRole);
    record(updated, "审核权限申请");
    new PermissionSettlement(permissions).settle(List.of(request.applicant()));
    return new Details(updated, applicant, target);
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

  private Set<Long> reviewScope(Applicant applicant) {
    return actor.administrator() && applicant.departmentId() != null ? departments.managedDepartmentIds(actor) : java.util.Collections.emptySet();
  }

  private Set<Long> reviewScope() {
    return actor.totalAdmin() ? null : departments.managedDepartmentIds(actor);
  }

  /** 从列表共用快照中获取已登记的申请目标。 */
  public static Permission permission(Snapshot graph, long id) {
    Permission permission = graph.permissions().get(id);
    if (permission == null) {
      throw new ManagementFailure(NOT_FOUND, "权限不存在。");
    }
    return permission;
  }

  private ManagementFailure missing() {
    return new ManagementFailure(NOT_FOUND, "申请不存在。");
  }

  private void record(Request request, String action) {
    audit.recordGlobal(actor, action, "权限ID " + request.permission() + "，状态 " + request.status(),
        new Target("PERMISSION_REQ", request.id(), "权限申请#" + request.id()));
  }
}
