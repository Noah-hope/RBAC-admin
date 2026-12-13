package com.rbac2.unified.service.fullpower.domain.model;

import static com.rbac2.unified.service.fullpower.domain.model.RequestStatus.APPROVED;
import static com.rbac2.unified.service.fullpower.domain.model.RequestStatus.REJECTED;
import static com.rbac2.unified.service.fullpower.domain.model.RequestStatus.SATISFIED;
import static com.rbac2.unified.service.fullpower.domain.model.RequestStatus.WITHDRAWN;
import static com.rbac2.unified.service.fullpower.domain.model.RequestStatus.requirePending;
import static com.rbac2.unified.service.shared.ManagementFailure.Reason.NOT_FOUND;

import com.rbac2.unified.service.fullpower.domain.collaboration.PermissionRequestDependencies;
import com.rbac2.unified.service.fullpower.domain.model.ApprovalCandidates.Candidate;
import com.rbac2.unified.service.fullpower.domain.model.RoleHierarchy.Snapshot;
import com.rbac2.unified.service.port.audit.gateway.OperationLogWriter.Target;
import com.rbac2.unified.service.shared.ManagementFailure;
import com.rbac2.unified.service.shared.SessionUser;
import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Map;
import java.util.Set;
import lombok.AccessLevel;
import lombok.AllArgsConstructor;
import lombok.Getter;
import lombok.experimental.Accessors;

/** 权限申请负责提交、撤回、审批和授权后结算。 */
@Getter
@Accessors(fluent = true)
@AllArgsConstructor(access = AccessLevel.PRIVATE)
public final class PermissionRequest {
  private final Long id;
  private final long applicantUserId;
  private final long permissionId;
  private final String reason;
  private final RequestStatus status;
  private final Long reviewerUserId;
  private final Long approvedRoleId;
  private final LocalDateTime createdAt;
  private final LocalDateTime reviewedAt;

  @Getter(AccessLevel.NONE)
  private transient PermissionRequestDependencies dependencies;

  /** 还原持久化状态，仓储传入空依赖，加载后由目录装配。 */
  public static PermissionRequest restore(
      Long id,
      long applicantUserId,
      long permissionId,
      String reason,
      RequestStatus status,
      Long reviewerUserId,
      Long approvedRoleId,
      LocalDateTime createdAt,
      LocalDateTime reviewedAt,
      PermissionRequestDependencies dependencies) {
    return new PermissionRequest(id, applicantUserId, permissionId, reason, status, reviewerUserId, approvedRoleId, createdAt, reviewedAt, dependencies);
  }

  /** 在当前用例内绑定协作端口。 */
  public PermissionRequest attach(PermissionRequestDependencies dependencies) {
    this.dependencies = dependencies;
    return this;
  }

  /** 创建待审核的权限申请。 */
  public static PermissionRequest create(long applicant, long permission, String reason,
      PermissionRequestDependencies dependencies) {
    return new PermissionRequest(null, applicant, permission, reason.strip(), RequestStatus.PENDING,
        null, null, LocalDateTime.now(ZoneOffset.UTC), null, dependencies);
  }

  /** 用于展示的申请和同一次查询得到的申请人、目标权限。 */
  public record Details(PermissionRequest request, Applicant applicant, Permission target) {}

  /** 仅审核人可见候选角色，角色来源按该次审核快照计算。 */
  public record Review(Details details, List<Option> candidates) {}

  /** 批准候选角色和附带的额外权限。 */
  public record Option(RoleHierarchy.Details role, List<Long> extra) {
    /** 仅最小权限角色可用于批准。 */
    public boolean selectable() {
      return extra.isEmpty();
    }
  }

  /** 附带申请人资料的权限申请页。 */
  public record Page(List<Details> items, long total) {}

  /** 可申请的应用和权限组。 */
  public record Choices(List<PermissionRequest.App> applications, List<Group> groups) {}

  /** 同一菜单下可申请的项目。 */
  public record Group(Permission menu, List<Permission> choices) {}

  /** 尚未获得菜单时只能先申请菜单，已获得后才能申请其按钮。 */
  public static Choices available(SessionUser actor, PermissionRequestDependencies dependencies) {
    Set<Long> owned = owned(actor.id(), dependencies);
    List<Group> groups = new RequestCatalog(actor.administrator()).groups(dependencies.roles().snapshot().permissions().values(), owned);
    return new Choices(dependencies.requests().applications(), groups);
  }

  /** 校验申请资格和重复申请。 */
  public Details submit(SessionUser actor) {
    Permission target = permission(dependencies.roles().snapshot(), permissionId);
    new RequestCatalog(actor.administrator()).requireSubmittable(target, owned(actor.id(), dependencies),
        dependencies.requests().pendingExists(actor.id(), target.id()));
    PermissionRequest request = dependencies.requests().submit(this);
    record(actor, request, "提交权限申请");
    return new Details(request, applicant(request), target);
  }

  /** 本人列表只按本人筛选，审核列表必须应用对应部门范围。 */
  public static Page list(SessionUser actor, String mode, String status, int page, int size,
      PermissionRequestDependencies dependencies) {
    boolean review = "REVIEW".equals(mode);
    Selection selected = dependencies.requests().search(review ? null : actor.id(), review ? reviewScope(actor, dependencies) : null, status, page, size);
    Map<Long, Applicant> applicants = dependencies.requests().applicants(selected.items().stream().map(PermissionRequest::applicantUserId).distinct().toList());
    Snapshot graph = dependencies.roles().snapshot();
    return new Page(selected.items().stream().map(request -> new Details(request, applicants.get(request.applicantUserId()),
        permission(graph, request.permissionId()))).toList(), selected.total());
  }

  /** 详情与批准共用候选角色策略，非审核人不返回候选角色。 */
  public Review details(SessionUser actor) {
    Applicant applicant = applicant(this);
    boolean reviewer = actor.totalAdmin() || reviewScope(actor, applicant).contains(applicant.departmentId());
    if (applicantUserId != actor.id() && !reviewer) {
      throw missing();
    }
    Snapshot snapshot = dependencies.roles().snapshot();
    RoleHierarchy graph = RoleHierarchy.from(snapshot);
    Permission target = permission(snapshot, permissionId);
    List<Candidate> candidates = reviewer ? ApprovalCandidates.candidates(snapshot.roles().values(),
        graph, target, owned(applicantUserId, dependencies)) : null;
    return new Review(new Details(this, applicant, target), candidates == null ? null : candidates.stream()
        .map(candidate -> new Option(graph.details(candidate.role(), dependencies.roles()), candidate.extra())).toList());
  }

  /** 只有本人可以撤回待审核申请。 */
  public Details withdraw(SessionUser actor) {
    if (actor.id() != applicantUserId) {
      throw missing();
    }
    requirePending(status);
    PermissionRequest updated = dependencies.requests().finish(id, WITHDRAWN, null, null);
    record(actor, updated, "撤回权限申请");
    return new Details(updated, applicant(updated), permission(dependencies.roles().snapshot(), updated.permissionId()));
  }

  /** 锁定后重算候选角色，授权和约束通过后才写入审核结果。 */
  public Details review(SessionUser actor, ReviewDecision decision, Long roleId) {
    Applicant applicant = applicant(this);
    Set<Long> scope = actor.totalAdmin() ? null : reviewScope(actor, applicant);
    if (scope != null && !scope.contains(applicant.departmentId())) {
      throw missing();
    }
    requirePending(status);
    Set<Long> owned = owned(applicantUserId, dependencies);
    Snapshot snapshot = dependencies.roles().snapshot();
    Permission target = permission(snapshot, permissionId);
    if (owned.contains(target.id())) {
      return new Details(dependencies.requests().finish(id, SATISFIED, null, null), applicant, target);
    }
    Long approvedRole = null;
    if (decision == ReviewDecision.APPROVE) {
      List<Candidate> candidates = ApprovalCandidates.candidates(snapshot.roles().values(),
          RoleHierarchy.from(snapshot), target, owned);
      ApprovalCandidates.requireSelectable(roleId, candidates);
      dependencies.requests().assignRole(applicantUserId, roleId);
      dependencies.constraints().validateAssignments(scope);
      approvedRole = roleId;
    }
    PermissionRequest updated = dependencies.requests().finish(id, approvedRole == null ? REJECTED : APPROVED, actor.id(), approvedRole);
    record(actor, updated, "审核权限申请");
    dependencies.settlement().settle(List.of(applicantUserId));
    return new Details(updated, applicant, target);
  }

  private static Set<Long> owned(long userId, PermissionRequestDependencies dependencies) {
    return dependencies.permissions().effectivePermissions(List.of(userId)).getOrDefault(userId, Set.of());
  }

  private Applicant applicant(PermissionRequest request) {
    return dependencies.requests().applicants(List.of(request.applicantUserId())).get(request.applicantUserId());
  }

  private Set<Long> reviewScope(SessionUser actor, Applicant applicant) {
    return actor.administrator() && applicant.departmentId() != null ? dependencies.departments().managedDepartmentIds(actor) : java.util.Collections.emptySet();
  }

  private static Set<Long> reviewScope(SessionUser actor, PermissionRequestDependencies dependencies) {
    return actor.totalAdmin() ? null : dependencies.departments().managedDepartmentIds(actor);
  }

  /** 从列表共用快照中获取已登记的申请目标。 */
  private static Permission permission(Snapshot graph, long id) {
    Permission permission = graph.permissions().get(id);
    if (permission == null) {
      throw new ManagementFailure(NOT_FOUND, "权限不存在。");
    }
    return permission;
  }

  private ManagementFailure missing() {
    return new ManagementFailure(NOT_FOUND, "申请不存在。");
  }

  private void record(SessionUser actor, PermissionRequest request, String action) {
    dependencies.audit().recordGlobal(actor, action, "权限ID " + request.permissionId() + "，状态 " + request.status(),
        new Target("PERMISSION_REQ", request.id(), "权限申请#" + request.id()));
  }

  /** 申请人事件范围。 */
  public record Applicant(String name, Long departmentId) {}

  /** 可申请目录中的应用。 */
  public record App(long id, String name, String code) {}

  /** 权限申请查询页。 */
  public record Selection(List<PermissionRequest> items, long total) {}
}
