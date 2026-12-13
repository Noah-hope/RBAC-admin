package com.rbac2.unified.service.structured.request;

import static com.rbac2.unified.service.shared.ManagementFailure.Reason.CONFLICT;
import static com.rbac2.unified.service.shared.ManagementFailure.Reason.FORBIDDEN;
import static com.rbac2.unified.service.shared.ManagementFailure.Reason.INVALID_REQUEST;
import static com.rbac2.unified.service.shared.ManagementFailure.Reason.NOT_FOUND;

import cn.edu.xmu.clonefactory.util.CloneFactory;
import com.rbac2.unified.infrastructure.persistence.JpaAuthorizationGraph.Graph;
import com.rbac2.unified.infrastructure.persistence.PermissionSummaryMapper;
import com.rbac2.unified.infrastructure.persistence.entity.BusinessApplication;
import com.rbac2.unified.infrastructure.persistence.entity.OperationLogTarget;
import com.rbac2.unified.infrastructure.persistence.entity.Permission;
import com.rbac2.unified.infrastructure.persistence.entity.PermissionRequest;
import com.rbac2.unified.infrastructure.persistence.entity.Role;
import com.rbac2.unified.infrastructure.persistence.entity.UserAccount;
import com.rbac2.unified.infrastructure.persistence.entity.UserRole;
import com.rbac2.unified.infrastructure.persistence.mapper.ApplicationMapper;
import com.rbac2.unified.infrastructure.persistence.mapper.PermissionMapper;
import com.rbac2.unified.infrastructure.persistence.mapper.PermissionRequestMapper;
import com.rbac2.unified.infrastructure.persistence.mapper.UserMapper;
import com.rbac2.unified.infrastructure.persistence.mapper.UserRoleMapper;
import com.rbac2.unified.service.port.auth.gateway.ProfileProtection;
import com.rbac2.unified.service.port.auth.gateway.UserRoleIntegrity;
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
import com.rbac2.unified.service.structured.audit.StructuredOperationLogService;
import com.rbac2.unified.service.structured.constraint.StructuredConstraintService;
import com.rbac2.unified.service.structured.department.StructuredDepartmentService;
import com.rbac2.unified.service.structured.permission.StructuredPermissionRequestSettlementService;
import com.rbac2.unified.service.structured.permission.StructuredRolePermissionService;
import jakarta.persistence.criteria.Predicate;
import jakarta.persistence.criteria.Root;
import jakarta.persistence.criteria.Subquery;
import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;
import lombok.RequiredArgsConstructor;
import org.springframework.context.annotation.Profile;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * 权限申请：用户申请自己尚未拥有的权限，管理员通过为其分配一个包含该权限的业务角色来批准。
 *
 * <p>只能批准不附带额外权限的角色，体现最小权限原则。部门管理员只能审核管理范围内用户的申请。
 */
@Service
@Profile("structured")
@RequiredArgsConstructor
public class StructuredPermissionRequestService implements PermissionRequestUseCase {

  private final ProfileProtection<UserAccount> protection;

  private final StructuredConstraintService constraints;
  private final UserRoleIntegrity<UserAccount> integrity;

  private final PermissionRequestMapper requests;

  private final PermissionMapper permissions;

  private final ApplicationMapper apps;

  private final UserMapper users;

  private final UserRoleMapper assignments;

  private final StructuredRolePermissionService effective;

  private final StructuredDepartmentService departments;

  private final StructuredOperationLogService logs;

  private final StructuredPermissionRequestSettlementService statuses;

  /**
   * 列出当前用户可以申请的权限，按应用和菜单分组。
   *
   * <p>尚未拥有的菜单作为整组申请；已拥有的菜单下列出尚未拥有的按钮。
   *
   * @param actor 当前操作人
   * @return 按应用 ID 排序的可申请权限
   */
  @Transactional(readOnly = true)
  @Override
  public RequestablePermissionsResult requestable(SessionUser actor) {
    Set<Long> owned = owned(actor.id());
    Graph graph = effective.load();
    List<Permission> all = permissions.findAll(Sort.by("id")).stream()
        .filter(permission -> effective.available(graph, permission.getId())).toList();
    List<RequestApplicationResult> result = new ArrayList<>();
    for (BusinessApplication app : apps.findAll(Sort.by("id"))) {
      List<RequestGroupResult> groups = new ArrayList<>();
      for (Permission menu : all) {
        if (!menu.getApplicationId().equals(app.getId())
            || !(Permission.MENU.equals(menu.getType()) || Permission.LOGIN.equals(menu.getType()))
            || !eligible(actor, app, menu)) {
          continue;
        }
        List<PermissionSummaryResult> available = new ArrayList<>();
        if (!owned.contains(menu.getId())) {
          available.add(PermissionSummaryMapper.toResult(menu));
        } else {
          for (Permission button : all) {
            if (menu.getId().equals(button.getParentId())
                && !owned.contains(button.getId())
                && eligible(actor, app, button)) {
              available.add(PermissionSummaryMapper.toResult(button));
            }
          }
        }
        if (!available.isEmpty()) {
          groups.add(new RequestGroupResult(PermissionSummaryMapper.toResult(menu), available));
        }
      }
      result.add(new RequestApplicationResult(app.getId(), app.getName(), app.getCode(), groups));
    }
    return new RequestablePermissionsResult(result);
  }

  /**
   * 提交权限申请。
   *
   * <p>已拥有的权限、已有待审核申请的权限不能再申请；按钮只能在已拥有所属菜单后申请。
   *
   * @param actor 当前操作人
   * @param input 申请的权限和理由
   * @return 提交后的申请
   * @throws ManagementFailure 权限不存在为 NOT_FOUND，属于固定管理员职责为 FORBIDDEN，不满足申请条件为 CONFLICT
   */
  @Transactional
  @Override
  public PermissionRequestResult submit(SessionUser actor, SubmitPermissionRequestCommand input) {
    Permission target =
        permissions
            .findById(input.getPermissionId())
            .orElseThrow(() -> new ManagementFailure(NOT_FOUND, "权限不存在。"));
    BusinessApplication app = apps.findById(target.getApplicationId()).orElseThrow();
    if (!effective.available(effective.load(), target.getId())) {
      throw new ManagementFailure(FORBIDDEN, "应用或权限已不可用。");
    }
    if (!eligible(actor, app, target)) {
      throw new ManagementFailure(FORBIDDEN, "该权限属于固定管理员职责，不能通过业务角色申请。");
    }
    Set<Long> owned = owned(actor.id());
    if (owned.contains(target.getId())
        || target.getParentId() != null && !owned.contains(target.getParentId())
        || requests.existsByApplicantUserIdAndPermissionIdAndStatus(
            actor.id(), target.getId(), PermissionRequest.PENDING)) {
      throw new ManagementFailure(CONFLICT, "已拥有、已有待审核申请，或尚未获得所属菜单。");
    }
    PermissionRequest request = CloneFactory.copy(new PermissionRequest(), input);
    request.setApplicantUserId(actor.id());
    request.setReason(input.getReason().strip());
    request.setStatus(PermissionRequest.PENDING);
    request.setCreatedAt(LocalDateTime.now(ZoneOffset.UTC));
    requests.save(request);
    log(actor, request, "提交权限申请");
    return view(request, null);
  }

  /**
   * 分页查询权限申请。
   *
   * <p>REVIEW 模式供管理员审核：总管理员看全部，部门管理员看管理范围内用户的申请；其他模式只看自己提交的申请。
   *
   * @param actor 当前操作人
   * @param mode 查询模式，REVIEW 表示审核视角
   * @param status 只查该状态，可为 {@code null}
   * @param page 页码，从 1 开始
   * @param size 每页条数
   * @return 按提交时间倒序的一页申请
   * @throws ManagementFailure REVIEW 模式下操作人不是管理员时为 FORBIDDEN
   */
  @Transactional(readOnly = true)
  @Override
  public PageResult<PermissionRequestResult> list(SessionUser actor, ListPermissionRequestsQuery criteria) {
    String mode = criteria.mode();
    String status = criteria.status();
    int page = criteria.page();
    int size = criteria.size();
    boolean review = "REVIEW".equals(mode);
    if (review) {
      actor.requireAdministrator();
    }
    List<Long> scope =
        review && !actor.totalAdmin()
            ? departments.managedDepartments(actor, null).stream().map(d -> d.getId()).toList()
            : List.<Long>of();
    Page<PermissionRequest> found =
        requests.findAll(
            (root, query, cb) -> {
              List<Predicate> predicates = new ArrayList<>();
              if (!review) {
                predicates.add(cb.equal(root.get("applicantUserId"), actor.id()));
              } else if (!actor.totalAdmin()) {
                Subquery<Long> applicant = query.subquery(Long.class);
                Root<UserAccount> account = applicant.from(UserAccount.class);
                applicant.select(account.get("id")).where(account.get("departmentId").in(scope));
                predicates.add(root.get("applicantUserId").in(applicant));
              }
              if (status != null) {
                predicates.add(cb.equal(root.get("status"), status));
              }
              return cb.and(predicates.toArray(Predicate[]::new));
            },
            PageRequest.of(page - 1, size, Sort.by(Sort.Direction.DESC, "createdAt", "id")));
    Map<Long, UserAccount> applicants =
        users.findAllById(found.stream().map(r -> r.getApplicantUserId()).distinct().toList()).stream()
            .collect(Collectors.toMap(u -> u.getId(), u -> u));
    Map<Long, Permission> requested =
        permissions
            .findAllById(found.stream().map(r -> r.getPermissionId()).distinct().toList())
            .stream()
            .collect(Collectors.toMap(p -> p.getId(), p -> p));
    return new PageResult<>(
        found.stream()
            .map(
                r ->
                    view(
                        r,
                        applicants.get(r.getApplicantUserId()),
                        requested.get(r.getPermissionId()),
                        null))
            .toList(),
        page,
        size,
        found.getTotalElements());
  }

  /**
   * 查询申请详情。有权审核时附带可批准的角色选项。
   *
   * @param actor 当前操作人
   * @param id 申请 ID
   * @return 申请详情
   * @throws ManagementFailure 申请不存在或不可见时为 NOT_FOUND
   */
  @Transactional(readOnly = true)
  @Override
  public PermissionRequestResult get(SessionUser actor, long id) {
    PermissionRequest request = requireVisible(actor, id, false);
    return view(
        request,
        canReview(actor, users.findById(request.getApplicantUserId()).orElseThrow())
            ? options(request)
            : null);
  }

  /**
   * 申请人撤回自己的待审核申请。
   *
   * @param actor 当前操作人
   * @param id 申请 ID
   * @return 撤回后的申请
   * @throws ManagementFailure 申请不存在或不是本人提交为 NOT_FOUND，已处理为 CONFLICT
   */
  @Transactional
  @Override
  public PermissionRequestResult withdraw(SessionUser actor, long id) {
    PermissionRequest request = requireVisible(actor, id, false);
    if (request.getApplicantUserId() != actor.id()) {
      throw new ManagementFailure(NOT_FOUND, "申请不存在。");
    }
    requirePending(request);
    request.setStatus(PermissionRequest.WITHDRAWN);
    log(actor, request, "撤回权限申请");
    return view(request, null);
  }

  /**
   * 审核待处理的申请。
   *
   * <p>申请人在审核前已获得该权限时，申请直接变为「已满足」，不再执行审核决定。批准时为申请人分配所选角色，
   * 该角色必须包含申请的权限且不附带额外权限。
   *
   * @param actor 当前操作人，必须能审核该申请人
   * @param id 申请 ID
   * @param input 审核决定和批准时选择的角色
   * @return 审核后的申请
   * @throws ManagementFailure 申请不存在或不可审核为 NOT_FOUND，已处理为 CONFLICT，所选角色不合适为 INVALID_REQUEST
   */
  @Transactional
  @Override
  public PermissionRequestResult review(SessionUser actor, long id, ReviewPermissionRequestCommand input) {
    constraints.lockForChange();
    PermissionRequest request = requireVisible(actor, id, true);
    requirePending(request);
    if (owned(request.getApplicantUserId()).contains(request.getPermissionId())) {
      request.setStatus(PermissionRequest.SATISFIED);
      return view(request, null);
    }
    if ("APPROVE".equals(input.decision())) {
      ApprovalOptionResult candidate =
          options(request).stream()
              .filter(o -> o.role().id() == input.roleId())
              .findFirst()
              .orElseThrow(() -> new ManagementFailure(INVALID_REQUEST, "请选择包含申请权限的业务角色。"));
      if (!candidate.selectable()) {
        throw new ManagementFailure(INVALID_REQUEST, "该角色附带无关权限，请先配置最小权限角色。");
      }
      UserRole assignment = new UserRole();
      assignment.setUserId(request.getApplicantUserId());
      assignment.setRoleId(input.roleId());
      UserAccount applicant = users.findById(request.getApplicantUserId()).orElseThrow();
      integrity.verifyUser(applicant);
      assignments.save(assignment);
      integrity.signUser(applicant);
      constraints.validateAssignments(actor);
      request.setStatus(PermissionRequest.APPROVED);
      request.setApprovedRoleId(input.roleId());
    } else {
      request.setStatus(PermissionRequest.REJECTED);
    }
    request.setReviewerUserId(actor.id());
    request.setReviewedAt(LocalDateTime.now(ZoneOffset.UTC));
    log(actor, request, "审核权限申请");
    statuses.settleUsers(List.of(request.getApplicantUserId()));
    return view(request, null);
  }

  /**
   * 列出包含申请权限的业务角色作为审核选项，标出各自会额外带来的权限；没有额外权限的才可选。
   */
  private List<ApprovalOptionResult> options(PermissionRequest request) {
    Permission permission = permissions.findById(request.getPermissionId()).orElseThrow();
    StructuredRolePermissionService.UserPermissions user = effective.forUser(request.getApplicantUserId());
    Graph graph = user.graph();
    Map<Long, Long> counts =
        assignments.countRoleUsers().stream()
            .collect(
                Collectors.toMap(
                    UserRoleMapper.RoleUserCount::getRoleId,
                    UserRoleMapper.RoleUserCount::getUserCount));
    List<ApprovalOptionResult> candidates = new ArrayList<>();
    for (Role role :
        graph.roles().values().stream().sorted(Comparator.comparing(r -> r.getId())).toList()) {
      if (!Role.BUSINESS.equals(role.getRoleType())) {
        continue;
      }
      Set<Long> rights = effective.effectiveIds(graph, role.getId());
      if (!rights.contains(request.getPermissionId())) {
        continue;
      }
      List<Long> extra =
          extraPermissions(
              rights, user.sources().keySet(), permission.getId(), permission.getParentId());
      candidates.add(
          new ApprovalOptionResult(
              effective.details(graph, role, counts.getOrDefault(role.getId(), 0L)),
              extra.isEmpty(),
              extra));
    }
    return candidates;
  }

  /**
   * 查找操作人可见的申请：申请人本人可见（审核除外），否则必须有权审核该申请人；不可见时按不存在处理。
   */
  private PermissionRequest requireVisible(SessionUser actor, long id, boolean review) {
    PermissionRequest request =
        requests.findById(id).orElseThrow(() -> new ManagementFailure(NOT_FOUND, "申请不存在。"));
    if (!review && request.getApplicantUserId() == actor.id()) {
      return request;
    }
    if (!canReview(actor, users.findById(request.getApplicantUserId()).orElseThrow())) {
      throw new ManagementFailure(NOT_FOUND, "申请不存在。");
    }
    return request;
  }

  /** 总管理员能审核所有人；部门管理员只能审核管理范围内部门的用户。 */
  private boolean canReview(SessionUser actor, UserAccount user) {
    if (actor.totalAdmin()) {
      return true;
    }
    if (!actor.departmentAdmin() || user.getDepartmentId() == null) {
      return false;
    }
    return departments.managedDepartments(actor, null).stream()
        .anyMatch(d -> d.getId().equals(user.getDepartmentId()));
  }

  /**
   * 判断权限能否通过申请获得。
   *
   * <p>业务应用的权限都可以申请；权限中心只开放用户、授权和审计三类资源，并且只对管理员开放，
   * 其余属于固定管理员职责。
   */
  private boolean eligible(SessionUser actor, BusinessApplication app, Permission permission) {
    if (!BusinessApplication.PERMISSION_CENTER.equals(app.getCode())) {
      return true;
    }
    String resource = permission.getCode().split(":", 2)[0];
    return Set.of("user", "assignment", "audit").contains(resource)
        && actor.administrator();
  }

  /** 用户当前拥有的有效权限 ID。 */
  private Set<Long> owned(long user) {
    return effective.forUser(user).sources().keySet();
  }

  /** 要求申请仍待审核，否则抛出 CONFLICT。 */
  private void requirePending(PermissionRequest request) {
    if (!PermissionRequest.PENDING.equals(request.getStatus())) {
      throw new ManagementFailure(CONFLICT, "申请已处理。");
    }
  }

  /** 查出申请人和权限后组装申请响应。 */
  private PermissionRequestResult view(PermissionRequest request, List<ApprovalOptionResult> options) {
    return view(
        request,
        users.findById(request.getApplicantUserId()).orElseThrow(),
        permissions.findById(request.getPermissionId()).orElseThrow(),
        options);
  }

  /** 组装申请响应；审核选项只在有权审核时给出，否则为 {@code null}。 */
  private PermissionRequestResult view(
      PermissionRequest request,
      UserAccount user,
      Permission permission,
      List<ApprovalOptionResult> options) {
    return new PermissionRequestResult(
        request.getId(),
        request.getApplicantUserId(),
        protection.name(user),
        user.getDepartmentId(),
        PermissionSummaryMapper.toResult(permission),
        request.getReason(),
        request.getStatus(),
        request.getReviewerUserId(),
        request.getApprovedRoleId(),
        request.getCreatedAt().toInstant(ZoneOffset.UTC),
        request.getReviewedAt() == null ? null : request.getReviewedAt().toInstant(ZoneOffset.UTC),
        options);
  }

  /** 写入申请相关的全局操作记录。 */
  private void log(SessionUser actor, PermissionRequest request, String action) {
    logs.recordGlobalChange(
        actor,
        action,
        "权限ID " + request.getPermissionId() + "，状态 " + request.getStatus(),
        OperationLogTarget.PERMISSION_REQUEST,
        request.getId(),
        "权限申请#" + request.getId());
  }

  /**
   * 计算批准某个角色时申请人会额外获得的权限。
   *
   * <p>被申请的权限本身、它的父菜单以及申请人已经拥有的权限都不算「额外」，结果按 ID 升序返回，
   * 让审核人看到稳定的顺序。
   *
   * @param selected 候选角色的全部有效权限 ID
   * @param owned 申请人当前已拥有的权限 ID
   * @param requested 被申请的权限 ID
   * @param parent 被申请权限的父菜单 ID，菜单权限本身为 {@code null}
   * @return 额外获得的权限 ID，升序
   */
  public static List<Long> extraPermissions(
      Set<Long> selected, Set<Long> owned, long requested, Long parent) {
    return selected.stream()
        .filter(id -> id != requested && !id.equals(parent) && !owned.contains(id))
        .sorted()
        .toList();
  }
}
