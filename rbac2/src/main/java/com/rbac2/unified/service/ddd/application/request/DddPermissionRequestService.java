package com.rbac2.unified.service.ddd.application.request;

import static com.rbac2.unified.service.shared.ManagementFailure.Reason.NOT_FOUND;

import com.rbac2.unified.service.ddd.application.constraint.ConstraintResultMapper;
import com.rbac2.unified.service.ddd.application.role.RoleResultMapper;
import com.rbac2.unified.service.ddd.domain.model.ApprovalCandidates;
import com.rbac2.unified.service.ddd.domain.model.AuthorizationConstraints;
import com.rbac2.unified.service.ddd.domain.model.AuthorizationConstraints.Snapshot;
import com.rbac2.unified.service.ddd.domain.model.AuthorizationRule;
import com.rbac2.unified.service.ddd.domain.model.DomainPage;
import com.rbac2.unified.service.ddd.domain.model.ManagementRole;
import com.rbac2.unified.service.ddd.domain.model.Permission;
import com.rbac2.unified.service.ddd.domain.model.PermissionCatalog;
import com.rbac2.unified.service.ddd.domain.model.PermissionRequest;
import com.rbac2.unified.service.ddd.domain.model.RequestCatalog;
import com.rbac2.unified.service.ddd.domain.model.RequestStatus;
import com.rbac2.unified.service.ddd.domain.model.ReviewDecision;
import com.rbac2.unified.service.ddd.domain.model.Role;
import com.rbac2.unified.service.ddd.domain.model.RoleHierarchy;
import com.rbac2.unified.service.ddd.domain.model.User;
import com.rbac2.unified.service.ddd.domain.repository.ApplicationDirectory;
import com.rbac2.unified.service.ddd.domain.repository.AuthorizationRuleRepository;
import com.rbac2.unified.service.ddd.domain.repository.BusinessApplicationRepository;
import com.rbac2.unified.service.ddd.domain.repository.DepartmentRepository;
import com.rbac2.unified.service.ddd.domain.repository.PermissionRepository;
import com.rbac2.unified.service.ddd.domain.repository.PermissionRequestRepository;
import com.rbac2.unified.service.ddd.domain.repository.RoleRepository;
import com.rbac2.unified.service.ddd.domain.repository.UserRepository;
import com.rbac2.unified.service.port.audit.gateway.OperationLogWriter;
import com.rbac2.unified.service.port.audit.gateway.OperationLogWriter.Target;
import com.rbac2.unified.service.port.permission.result.PermissionSummaryResult;
import com.rbac2.unified.service.port.request.PermissionRequestUseCase;
import com.rbac2.unified.service.port.request.command.ReviewPermissionRequestCommand;
import com.rbac2.unified.service.port.request.command.SubmitPermissionRequestCommand;
import com.rbac2.unified.service.port.request.query.ListPermissionRequestsQuery;
import com.rbac2.unified.service.port.request.result.ApprovalOptionResult;
import com.rbac2.unified.service.port.request.result.PermissionRequestResult;
import com.rbac2.unified.service.port.request.result.RequestApplicationResult;
import com.rbac2.unified.service.port.request.result.RequestGroupResult;
import com.rbac2.unified.service.port.request.result.RequestablePermissionsResult;
import com.rbac2.unified.service.port.shared.result.PageResult;
import com.rbac2.unified.service.shared.ManagementFailure;
import com.rbac2.unified.service.shared.SessionUser;
import java.time.Instant;
import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Function;
import java.util.stream.Collectors;
import lombok.RequiredArgsConstructor;
import org.springframework.context.annotation.Profile;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * 应用服务：权限申请的目录、提交、查询、撤回和审核。
 *
 * <p>只负责编排和权限守卫：能否申请由 {@link RequestCatalog} 判断，候选角色由 {@link ApprovalCandidates} 计算，
 * 状态流转由 {@link PermissionRequest} 完成。审核范围（总管理员全部、部门管理员本部门及下级部门的员工）由
 * {@link SessionUser} 计算；越界和不存在一样返回"申请不存在"，不暴露申请是否存在。
 */
@Service
@Profile("ddd")
@RequiredArgsConstructor
public class DddPermissionRequestService implements PermissionRequestUseCase {
  private final PermissionRequestRepository requests;
  private final PermissionRepository permissions;
  private final BusinessApplicationRepository businessApplications;
  private final UserRepository users;
  private final RoleRepository roles;
  private final DepartmentRepository departments;
  private final ApplicationDirectory applications;
  private final RoleResultMapper roleMapper;
  private final OperationLogWriter recorder;
  private final AuthorizationRuleRepository rules;
  private final ConstraintResultMapper constraintMapper;
  private final AuthorizationConstraints policy = new AuthorizationConstraints();

  /** 本人可申请的权限目录：按应用和菜单分组，已拥有（直接或继承）的权限不列出。 */
  @Override
  @Transactional(readOnly = true)
  public RequestablePermissionsResult requestable(SessionUser actor) {
    RequestCatalog catalog = catalogOf(actor, permissions.loadCatalog());
    return new RequestablePermissionsResult(
        businessApplications.findAll().stream()
            .map(
                app ->
                    new RequestApplicationResult(
                        app.getId(),
                        app.getName(),
                        app.getCode(),
                        catalog.groupsIn(app.getId()).stream()
                            .map(
                                group ->
                                    new RequestGroupResult(
                                        permissionSummary(group.menu()),
                                        group.permissions().stream()
                                            .map(DddPermissionRequestService::permissionSummary)
                                            .toList()))
                            .toList()))
            .toList());
  }

  /** 提交权限申请，申请人取自登录令牌，写入全局操作记录。 */
  @Override
  @Transactional
  public PermissionRequestResult submit(SessionUser actor, SubmitPermissionRequestCommand input) {
    long permissionId = input.getPermissionId();
    String reason = input.getReason();
    PermissionCatalog catalog = permissions.loadCatalog();
    PermissionRequest request =
        PermissionRequest.submit(
            actor.id(),
            permissionId,
            reason,
            catalogOf(actor, catalog),
            requests.existsPending(actor.id(), permissionId));
    requests.save(request);
    record(actor, request, "提交权限申请");
    return view(request, applicantOf(request), catalog, null);
  }

  /** 分页查询申请：MINE 只看本人提交的；REVIEW 仅限管理员，按审核范围列出。 */
  @Override
  @Transactional(readOnly = true)
  public PageResult<PermissionRequestResult> list(SessionUser actor, ListPermissionRequestsQuery query) {
    boolean review = "REVIEW".equals(query.mode());
    RequestStatus status = query.status() == null ? null : RequestStatus.valueOf(query.status());
    int page = query.page();
    int pageSize = query.size();
    DomainPage<PermissionRequest> found;
    if (review) {
      actor.requireAdministrator();
      Set<Long> scope =
          actor.totalAdmin()
              ? null
              : departments.loadTree().scopeOf(actor);
      found = requests.findForReview(scope, status, page, pageSize);
    } else {
      found = requests.findByApplicant(actor.id(), status, page, pageSize);
    }
    Map<Long, User> applicants =
        users
            .findAllById(
                found.items().stream().map(PermissionRequest::getApplicantUserId).distinct().toList())
            .stream()
            .collect(Collectors.toMap(User::getId, Function.identity()));
    PermissionCatalog catalog = permissions.loadCatalog();
    return new PageResult<>(
        found.items().stream()
            .map(r -> view(r, applicants.get(r.getApplicantUserId()), catalog, null))
            .toList(),
        page,
        pageSize,
        found.total());
  }

  /** 查看申请：申请人本人或有权审核者可见；有权审核者同时看到按当前授权计算的候选角色。 */
  @Override
  @Transactional(readOnly = true)
  public PermissionRequestResult get(SessionUser actor, long requestId) {
    PermissionRequest request = requireVisible(actor, requestId, false);
    User applicant = applicantOf(request);
    PermissionCatalog catalog = permissions.loadCatalog();
    return view(
        request,
        applicant,
        catalog,
        canReview(actor, applicant) ? options(request, applicant, catalog) : null);
  }

  /** 申请人撤回待审核申请，申请记录保留，写入全局操作记录。 */
  @Override
  @Transactional
  public PermissionRequestResult withdraw(SessionUser actor, long requestId) {
    PermissionRequest request = requireVisible(actor, requestId, false);
    request.withdrawBy(actor.id());
    requests.save(request);
    record(actor, request, "撤回权限申请");
    return view(request, applicantOf(request), permissions.loadCatalog(), null);
  }

  /**
   * 审核权限申请。
   *
   * <p>申请人已经拥有所申请权限时直接转为已满足，不记录审核人和操作记录；通过时按当前授权重新计算候选角色，
   * 只为申请人建立与所选角色的关联；之后结算申请人的其他待审核申请。
   */
  @Override
  @Transactional
  public PermissionRequestResult review(SessionUser actor, long requestId, ReviewPermissionRequestCommand input) {
    ReviewDecision decision = ReviewDecision.valueOf(input.decision());
    Long roleId = input.roleId();
    rules.lockChanges();
    PermissionRequest request = requireVisible(actor, requestId, true);
    request.ensurePending();
    User applicant = applicantOf(request);
    RoleHierarchy hierarchy = roles.loadHierarchy();
    PermissionCatalog catalog = permissions.loadCatalog();
    Set<Long> owned = applicant.effectivePermissionIds(hierarchy);
    if (request.settleWith(owned)) {
      requests.save(request);
      return view(request, applicant, catalog, null);
    }
    if (decision == ReviewDecision.APPROVE) {
      request.approve(
          roleId,
          actor.id(),
          ApprovalCandidates.evaluate(catalog.get(request.getPermissionId()), owned, hierarchy));
      applicant.grantBusinessRoles(Set.of(roleId));
      users.save(applicant);
      validateConstraints(actor, true);
    } else {
      request.reject(actor.id());
    }
    requests.save(request);
    record(actor, request, "审核权限申请");
    settlePendingRequests(List.of(applicant.getId()));
    return view(request, applicant, catalog, null);
  }

  /** 构造当前用户的申请目录：有效权限包含直接和继承来源，停用账号没有任何权限。 */
  private RequestCatalog catalogOf(SessionUser actor, PermissionCatalog catalog) {
    User applicant = users.findById(actor.id()).orElseThrow();
    return new RequestCatalog(
        catalog,
        businessApplications.findAll(),
        applicant.effectivePermissionIds(roles.loadHierarchy()),
        ManagementRole.valueOf(actor.managementRole()));
  }

  /** 按申请人和全部角色的当前配置计算候选角色，并组装角色详情。 */
  private List<ApprovalOptionResult> options(
      PermissionRequest request, User applicant, PermissionCatalog catalog) {
    List<Role> all = roles.findAll();
    RoleHierarchy hierarchy = RoleHierarchy.of(all);
    Map<Long, Role> byId = all.stream().collect(Collectors.toMap(Role::getId, Function.identity()));
    Map<Long, String> applicationNames = applications.namesById();
    return ApprovalCandidates.evaluate(
            catalog.get(request.getPermissionId()),
            applicant.effectivePermissionIds(hierarchy),
            hierarchy)
        .all()
        .stream()
        .map(
            candidate ->
                new ApprovalOptionResult(
                    roleMapper.details(
                        byId.get(candidate.roleId()),
                        hierarchy,
                        catalog,
                        users.countHolding(candidate.roleId()),
                        applicationNames),
                    candidate.selectable(),
                    candidate.extraPermissionIds()))
        .toList();
  }

  /** 读取操作者可见的申请：查看和撤回时申请人本人可见，审核时只看审核范围；不可见与不存在一样处理。 */
  private PermissionRequest requireVisible(SessionUser actor, long requestId, boolean review) {
    PermissionRequest request = requests.findById(requestId).orElseThrow(this::notFound);
    if (!review && request.isAppliedBy(actor.id())) return request;
    if (!canReview(actor, applicantOf(request))) throw notFound();
    return request;
  }

  /** 总管理员可审核全部申请；部门管理员只能审核本部门及下级部门员工的申请。 */
  private boolean canReview(SessionUser actor, User applicant) {
    if (actor.totalAdmin()) return true;
    if (!actor.departmentAdmin()
        || applicant.getDepartmentId() == null) return false;
    return departments.loadTree().scopeOf(actor)
        .contains(applicant.getDepartmentId());
  }

  /** 读取申请人；申请表有外键，申请人一定存在。 */
  private User applicantOf(PermissionRequest request) {
    return users.findById(request.getApplicantUserId()).orElseThrow();
  }

  /** 写入全局操作记录。 */
  private void record(SessionUser actor, PermissionRequest request, String action) {
    recorder.recordGlobal(
        actor,
        action,
        "权限ID " + request.getPermissionId() + "，状态 " + request.getStatus().name(),
        new Target("PERMISSION_REQ", request.getId(), "权限申请#" + request.getId()));
  }

  /** 组装申请结果。 */
  private static PermissionRequestResult view(
      PermissionRequest request,
      User applicant,
      PermissionCatalog catalog,
      List<ApprovalOptionResult> options) {
    return new PermissionRequestResult(
        request.getId(),
        request.getApplicantUserId(),
        applicant.getName(),
        applicant.getDepartmentId(),
        permissionSummary(catalog.get(request.getPermissionId())),
        request.getReason(),
        request.getStatus().name(),
        request.getReviewerUserId(),
        request.getApprovedRoleId(),
        utc(request.getCreatedAt()),
        utc(request.getReviewedAt()),
        options);
  }

  /** 数据库中的 UTC 时间转换为时间点，null 保持 null。 */
  private static Instant utc(LocalDateTime time) {
    return time == null ? null : time.toInstant(ZoneOffset.UTC);
  }

  /** 申请不存在或不可见。 */
  private ManagementFailure notFound() {
    return new ManagementFailure(NOT_FOUND, "申请不存在。");
  }

  /** 由权限目录中的权限转换。 */
  private static PermissionSummaryResult permissionSummary(Permission permission) {
    return new PermissionSummaryResult(
        permission.id(),
        permission.applicationId(),
        permission.name(),
        permission.code(),
        permission.type().name(),
        permission.parentId());
  }

  /** 使用事务中的授权结果检查所有受影响规则。 */
  private void validateConstraints(SessionUser actor, boolean assignmentsOnly) {
    List<AuthorizationRule> active = rules.findActive();
    if (!policy.hasApplicableRules(active, assignmentsOnly)) {
      return;
    }
    List<Role> currentRoles = roles.findAll();
    Snapshot state = new Snapshot(currentRoles, RoleHierarchy.of(currentRoles),
        users.findAll(), permissions.loadCatalog());
    Set<Long> scope = actor.totalAdmin() ? null : departments.loadTree().scopeOf(actor);
    constraintMapper.rejectIfAny(policy.evaluateVisible(active, state, assignmentsOnly, scope));
  }

  /** 在授权变更事务中读取最新权限，只保存本次结算发生变化的申请。 */
  private void settlePendingRequests(Collection<Long> userIds) {
    if (userIds.isEmpty()) {
      return;
    }
    List<PermissionRequest> pending = requests.findPendingByApplicants(userIds);
    if (pending.isEmpty()) {
      return;
    }
    List<User> applicants = users.findAllById(
        pending.stream().map(PermissionRequest::getApplicantUserId).distinct().toList());
    List<PermissionRequest> settled = PermissionRequest.settleAll(pending, applicants, roles.loadHierarchy());
    if (!settled.isEmpty()) {
      requests.saveStatuses(settled);
    }
  }
}
