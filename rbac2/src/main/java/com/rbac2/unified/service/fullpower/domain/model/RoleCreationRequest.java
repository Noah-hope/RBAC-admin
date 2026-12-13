package com.rbac2.unified.service.fullpower.domain.model;

import static com.rbac2.unified.service.fullpower.domain.model.RequestStatus.APPROVED;
import static com.rbac2.unified.service.fullpower.domain.model.RequestStatus.REJECTED;
import static com.rbac2.unified.service.fullpower.domain.model.RequestStatus.requirePending;
import static com.rbac2.unified.service.shared.ManagementFailure.Reason.NOT_FOUND;

import com.rbac2.unified.service.fullpower.domain.collaboration.RoleCreationRequestDependencies;
import com.rbac2.unified.service.fullpower.domain.model.RoleHierarchy.Snapshot;
import com.rbac2.unified.service.port.audit.gateway.OperationLogWriter.Target;
import com.rbac2.unified.service.shared.ManagementFailure;
import com.rbac2.unified.service.shared.SessionUser;
import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeSet;
import lombok.AccessLevel;
import lombok.AllArgsConstructor;
import lombok.Getter;
import lombok.experimental.Accessors;

/** 角色创建申请保留提交时的继承快照，批准时重新验证。 */
@Getter
@Accessors(fluent = true)
@AllArgsConstructor(access = AccessLevel.PRIVATE)
public final class RoleCreationRequest {
  private final Long id;
  private final long applicantUserId;
  private final String roleName;
  private final String roleDescription;
  private final Set<Long> permissionIds;
  private final List<ParentRoleSnapshot> parentRoles;
  private final RequestStatus status;
  private final Long reviewerUserId;
  private final Long createdRoleId;
  private final LocalDateTime createdAt;
  private final LocalDateTime reviewedAt;

  @Getter(AccessLevel.NONE)
  private transient RoleCreationRequestDependencies dependencies;

  /** 还原持久化状态，仓储传入空依赖，加载后由目录装配。 */
  public static RoleCreationRequest restore(
      Long id,
      long applicantUserId,
      String roleName,
      String roleDescription,
      Set<Long> permissionIds,
      List<ParentRoleSnapshot> parentRoles,
      RequestStatus status,
      Long reviewerUserId,
      Long createdRoleId,
      LocalDateTime createdAt,
      LocalDateTime reviewedAt,
      RoleCreationRequestDependencies dependencies) {
    return new RoleCreationRequest(id, applicantUserId, roleName, roleDescription, Set.copyOf(permissionIds), List.copyOf(parentRoles), status, reviewerUserId, createdRoleId, createdAt, reviewedAt, dependencies);
  }

  /** 在当前用例内绑定协作端口。 */
  public RoleCreationRequest attach(RoleCreationRequestDependencies dependencies) {
    this.dependencies = dependencies;
    return this;
  }

  /** 验证申请人和角色配置，固定父角色名称。 */
  public static RoleCreationRequest create(SessionUser actor, RoleConfiguration draft,
      RoleCreationRequestDependencies dependencies) {
    if (!actor.departmentAdmin()) {
      throw new ManagementFailure(ManagementFailure.Reason.FORBIDDEN, "仅部门管理员提交角色创建申请。");
    }
    RoleHierarchy hierarchy = RoleHierarchy.from(dependencies.role().roles().snapshot());
    hierarchy.validateNew(Role.create(draft, dependencies.role()));
    List<ParentRoleSnapshot> parents = draft.parents().stream()
        .map(id -> new ParentRoleSnapshot(id, hierarchy.require(id).name())).toList();
    return new RoleCreationRequest(null, actor.id(), draft.name(), draft.description(), Set.copyOf(draft.permissions()),
        parents, RequestStatus.PENDING, null, null, LocalDateTime.now(ZoneOffset.UTC), null, dependencies);
  }

  /** 申请及关联角色的当前快照。 */
  public record Entry(RoleCreationRequest request, Snapshot snapshot) {}

  /** 同一页申请共用的角色快照。 */
  public record Page(RoleCreationRequest.Selection selection, Snapshot snapshot) {}

  /** 拟建角色的有效权限和来源。 */
  public record Preview(Permission permission, Acquisition acquisition, List<Role> sources) {}

  /** 原申请及继承权限预览。 */
  public record Details(Entry entry, List<Preview> effective) {}

  /** 总管理员查看全部申请，部门管理员只查看本人。 */
  public static Page list(SessionUser actor, String status, int page, int size,
      RoleCreationRequestDependencies dependencies) {
    actor.requireAdministrator();
    return new Page(dependencies.requests().search(actor.totalAdmin() ? null : actor.id(), status, page, size), dependencies.role().roles().snapshot());
  }

  /** 持久化提交时的权限和父角色快照。 */
  public Entry submit(SessionUser actor) {
    RoleCreationRequest saved = dependencies.requests().submit(this);
    log(actor, saved, "提交角色创建申请");
    return new Entry(saved, dependencies.role().roles().snapshot());
  }

  /** 申请仅向申请人和总管理员可见。 */
  public Details details(SessionUser actor) {
    if (!actor.totalAdmin() && applicantUserId != actor.id()) {
      throw missing();
    }
    Snapshot snapshot = dependencies.role().roles().snapshot();
    boolean missingParent = parentRoles.stream().anyMatch(parent -> !snapshot.roles().containsKey(parent.id()));
    return new Details(new Entry(this, snapshot), missingParent ? null : preview(snapshot));
  }

  /** 只有实际创建成功才能记录批准，拒绝时保留原申请快照。 */
  public Entry review(SessionUser actor, ReviewDecision decision, RoleConfiguration draft) {
    requirePending(status);
    boolean approve = decision == ReviewDecision.APPROVE;
    Long created = approve ? Role.create(draft, dependencies.role()).createUnderLock(actor) : null;
    RoleCreationRequest result = dependencies.requests().finish(id, actor.id(), approve ? APPROVED : REJECTED, created);
    log(actor, result, "审核角色创建申请");
    return new Entry(result, dependencies.role().roles().snapshot());
  }

  private ManagementFailure missing() {
    return new ManagementFailure(NOT_FOUND, "申请不存在。");
  }

  private List<Preview> preview(Snapshot snapshot) {
    RoleHierarchy graph = RoleHierarchy.from(snapshot);
    Map<Long, Set<Long>> inherited = graph.sources(parentRoles.stream().map(ParentRoleSnapshot::id).toList(), true);
    Set<Long> ids = new TreeSet<>(inherited.keySet());
    ids.addAll(permissionIds);
    return ids.stream().map(id -> {
      Permission p = graph.permission(id);
      List<Role> sources = inherited.getOrDefault(id, Set.of()).stream().sorted()
          .map(graph::require).toList();
      Acquisition acquisition = Acquisition.of(permissionIds.contains(id), !sources.isEmpty());
      return new Preview(p, acquisition, sources);
    }).toList();
  }

  private void log(SessionUser actor, RoleCreationRequest request, String action) {
    String detail = "状态 " + request.status() + (request.createdRoleId() == null ? ""
        : "，实际创建角色 ID " + request.createdRoleId());
    dependencies.role().audit().recordGlobal(actor, action, detail, new Target("ROLE_REQUEST", request.id(), request.roleName()));
  }

  /** 在读取受保护资源前校验总管理员身份。 */
  public static void requireManagement(SessionUser actor) {
    actor.requireTotalAdmin();
  }

  /** 匹配的申请及总量。 */
  public record Selection(List<RoleCreationRequest> items, long total) {}
}
