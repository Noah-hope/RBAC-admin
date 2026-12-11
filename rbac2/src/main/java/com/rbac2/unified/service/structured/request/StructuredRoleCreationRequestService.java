package com.rbac2.unified.service.structured.request;

import com.rbac2.unified.infrastructure.persistence.JpaAuthorizationGraph.Graph;
import com.rbac2.unified.infrastructure.persistence.entity.OperationLogTarget;
import com.rbac2.unified.infrastructure.persistence.entity.Role;
import com.rbac2.unified.infrastructure.persistence.entity.RoleCreationRequest;
import com.rbac2.unified.infrastructure.persistence.entity.RoleCreationRequestInheritance;
import com.rbac2.unified.infrastructure.persistence.entity.RoleCreationRequestPermission;
import com.rbac2.unified.infrastructure.persistence.mapper.RoleCreationRequestInheritanceMapper;
import com.rbac2.unified.infrastructure.persistence.mapper.RoleCreationRequestMapper;
import com.rbac2.unified.infrastructure.persistence.mapper.RoleCreationRequestPermissionMapper;
import com.rbac2.unified.infrastructure.persistence.mapper.UserMapper;
import com.rbac2.unified.service.port.request.RoleCreationRequestUseCase;
import com.rbac2.unified.service.port.request.command.ReviewRoleCreationCommand;
import com.rbac2.unified.service.port.request.query.ListRoleCreationRequestsQuery;
import com.rbac2.unified.service.port.request.result.RequestInheritedRoleResult;
import com.rbac2.unified.service.port.request.result.RoleCreationDetailsResult;
import com.rbac2.unified.service.port.request.result.RoleCreationRequestResult;
import com.rbac2.unified.service.port.role.command.ConfigureRoleCommand;
import com.rbac2.unified.service.port.role.result.EffectivePermissionResult;
import com.rbac2.unified.service.port.role.result.RoleDetailsResult;
import com.rbac2.unified.service.port.role.result.RoleRefResult;
import com.rbac2.unified.service.port.shared.result.PageResult;
import com.rbac2.unified.service.shared.ManagementFailure;
import com.rbac2.unified.service.shared.SessionUser;
import com.rbac2.unified.service.structured.audit.StructuredOperationLogService;
import com.rbac2.unified.service.structured.constraint.StructuredConstraintService;
import com.rbac2.unified.service.structured.role.RolePermissionService;
import com.rbac2.unified.service.structured.role.StructuredRoleService;
import jakarta.persistence.criteria.Predicate;
import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.util.ArrayList;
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
import static com.rbac2.unified.service.shared.ManagementFailure.Reason.CONFLICT;
import static com.rbac2.unified.service.shared.ManagementFailure.Reason.FORBIDDEN;
import static com.rbac2.unified.service.shared.ManagementFailure.Reason.NOT_FOUND;
import static com.rbac2.unified.service.structured.department.StructuredDepartmentService.isTotalAdmin;
import static com.rbac2.unified.service.structured.department.StructuredDepartmentService.requireAdministrator;
import static com.rbac2.unified.service.structured.department.StructuredDepartmentService.requireTotalAdmin;

/**
 * 新建角色申请：部门管理员提交新业务角色的配置，由总管理员审核；批准时由总管理员确认的配置创建角色。
 *
 * <p>申请保存父角色的名称快照，父角色后来被删除时仍能显示，并据此停止有效权限预览。
 */
@Service
@Profile("structured")
@RequiredArgsConstructor
public class StructuredRoleCreationRequestService implements RoleCreationRequestUseCase {

  private final com.rbac2.unified.infrastructure.security.DataProtection protection;

  private final RoleCreationRequestMapper requests;

  private final RoleCreationRequestPermissionMapper links;

  private final StructuredRoleService roles;
  private final StructuredConstraintService constraints;

  private final RoleCreationRequestInheritanceMapper parents;

  private final RolePermissionService effective;

  private final UserMapper users;

  private final StructuredOperationLogService logs;

  /**
   * 提交新建角色申请。配置按新增角色的同一套规则校验。
   *
   * @param actor 当前操作人，必须是部门管理员
   * @param input 待建角色的配置
   * @return 提交后的申请
   * @throws ManagementFailure 不是部门管理员为 FORBIDDEN，配置不合法为 INVALID_REQUEST
   */
  @Transactional
  @Override
  public RoleCreationRequestResult submit(SessionUser actor, ConfigureRoleCommand input) {
    if (!Role.DEPARTMENT_ADMIN.equals(actor.managementRole())) {
      throw new ManagementFailure(FORBIDDEN, "仅部门管理员提交角色创建申请。");
    }
    List<RoleRefResult> selectedParents = roles.validateNew(input);
    RoleCreationRequest request = new RoleCreationRequest();
    request.setApplicantUserId(actor.id());
    request.setRoleName(input.getName());
    request.setRoleDescription(input.getDescription());
    request.setStatus(RoleCreationRequest.PENDING);
    request.setCreatedAt(LocalDateTime.now(ZoneOffset.UTC));
    requests.save(request);
    links.saveAll(
        input.getPermissionIds().stream()
            .map(
                id -> {
                  RoleCreationRequestPermission link = new RoleCreationRequestPermission();
                  link.setRequestId(request.getId());
                  link.setPermissionId(id);
                  return link;
                })
            .toList());
    parents.saveAll(
        selectedParents.stream()
            .map(
                parent -> {
                  RoleCreationRequestInheritance link = new RoleCreationRequestInheritance();
                  link.setRequestId(request.getId());
                  link.setInheritedRoleId(parent.id());
                  link.setInheritedRoleName(parent.name());
                  return link;
                })
            .toList());
    log(actor, request, "提交角色创建申请");
    return view(request);
  }

  /**
   * 分页查询新建角色申请：总管理员看全部，部门管理员只看自己提交的。
   *
   * @param actor 当前操作人，必须是管理员
   * @param status 只查该状态，可为 {@code null}
   * @param page 页码，从 1 开始
   * @param size 每页条数
   * @return 按提交时间倒序的一页申请
   */
  @Transactional(readOnly = true)
  @Override
  public PageResult<RoleCreationRequestResult> list(SessionUser actor, ListRoleCreationRequestsQuery criteria) {
    String status = criteria.status();
    int page = criteria.page();
    int size = criteria.size();
    requireAdministrator(actor);
    Page<RoleCreationRequest> found =
        requests.findAll(
            (root, query, cb) -> {
              List<Predicate> conditions = new ArrayList<>();
              if (!isTotalAdmin(actor)) {
                conditions.add(cb.equal(root.get("applicantUserId"), actor.id()));
              }
              if (status != null) {
                conditions.add(cb.equal(root.get("status"), status));
              }
              return cb.and(conditions.toArray(Predicate[]::new));
            },
            PageRequest.of(page - 1, size, Sort.by(Sort.Direction.DESC, "createdAt", "id")));
    return new PageResult<>(
        views(found.getContent(), effective.load()), page, size, found.getTotalElements());
  }

  /**
   * 查询申请详情及按当前关系图预览的有效权限。
   *
   * <p>部门管理员查询他人的申请时按不存在处理，不暴露申请是否存在。有父角色已被删除时预览为 {@code null}。
   *
   * @param actor 当前操作人
   * @param id 申请 ID
   * @return 申请详情和有效权限预览
   * @throws ManagementFailure 申请不存在或不可见时为 NOT_FOUND
   */
  @Transactional(readOnly = true)
  @Override
  public RoleCreationDetailsResult get(SessionUser actor, long id) {
    RoleCreationRequest request = requireRequest(id);
    if (!isTotalAdmin(actor) && request.getApplicantUserId() != actor.id()) {
      throw new ManagementFailure(NOT_FOUND, "申请不存在。");
    }
    Graph graph = effective.load();
    RoleCreationRequestResult original = views(List.of(request), graph).getFirst();
    List<EffectivePermissionResult> preview =
        original.inheritedRoles().stream().anyMatch(parent -> !parent.exists())
            ? null
            : effective.preview(
                graph,
                Set.copyOf(original.permissionIds()),
                original.inheritedRoles().stream().map(RequestInheritedRoleResult::id).toList());
    return new RoleCreationDetailsResult(original, preview);
  }

  /**
   * 审核待处理的申请。批准时按审核人提交的角色配置创建角色，配置可以与申请不同。
   *
   * @param actor 当前操作人，必须是总管理员
   * @param id 申请 ID
   * @param input 审核决定和批准时的角色配置
   * @return 审核后的申请
   * @throws ManagementFailure 申请不存在为 NOT_FOUND，已处理为 CONFLICT，角色配置不合法或名称重复
   */
  @Transactional
  @Override
  public RoleCreationRequestResult review(SessionUser actor, long id, ReviewRoleCreationCommand input) {
    requireTotalAdmin(actor);
    constraints.lockForChange();
    RoleCreationRequest request = requireRequest(id);
    if (!RoleCreationRequest.PENDING.equals(request.getStatus())) {
      throw new ManagementFailure(CONFLICT, "申请已处理。");
    }
    if ("APPROVE".equals(input.decision())) {
      RoleDetailsResult role = roles.create(actor, input.role());
      request.setCreatedRoleId(role.id());
      request.setStatus(RoleCreationRequest.APPROVED);
    } else {
      request.setStatus(RoleCreationRequest.REJECTED);
    }
    request.setReviewerUserId(actor.id());
    request.setReviewedAt(LocalDateTime.now(ZoneOffset.UTC));
    log(actor, request, "审核角色创建申请");
    return view(request);
  }

  /** 按 ID 查找申请，不存在时抛出 NOT_FOUND。 */
  private RoleCreationRequest requireRequest(long id) {
    return requests
        .findById(id)
        .orElseThrow(() -> new ManagementFailure(NOT_FOUND, "申请不存在。"));
  }

  /** 组装单个申请的响应。 */
  private RoleCreationRequestResult view(RoleCreationRequest r) {
    return views(List.of(r), effective.load()).getFirst();
  }

  /**
   * 批量组装申请响应，一次查出申请人姓名、申请的权限和父角色快照；父角色是否仍存在以关系图为准。
   */
  private List<RoleCreationRequestResult> views(
      List<RoleCreationRequest> rows, Graph graph) {
    if (rows.isEmpty()) {
      return List.of();
    }
    List<Long> ids = rows.stream().map(r -> r.getId()).toList();
    Map<Long, String> names =
        users.findAllById(rows.stream().map(r -> r.getApplicantUserId()).distinct().toList()).stream()
            .collect(Collectors.toMap(u -> u.getId(), protection::name));
    Map<Long, List<Long>> direct =
        links.findByRequestIdInOrderByPermissionId(ids).stream()
            .collect(
                Collectors.groupingBy(
                    link -> link.getRequestId(),
                    Collectors.mapping(link -> link.getPermissionId(), Collectors.toList())));
    Map<Long, List<RequestInheritedRoleResult>> snapshots =
        parents.findByRequestIdInOrderByInheritedRoleId(ids).stream()
            .collect(
                Collectors.groupingBy(
                    link -> link.getRequestId(),
                    Collectors.mapping(
                        link ->
                            new RequestInheritedRoleResult(
                                link.getInheritedRoleId(),
                                link.getInheritedRoleName(),
                                graph.roles().containsKey(link.getInheritedRoleId())),
                        Collectors.toList())));
    return rows.stream()
        .map(
            r ->
                new RoleCreationRequestResult(
                    r.getId(),
                    r.getApplicantUserId(),
                    names.get(r.getApplicantUserId()),
                    r.getRoleName(),
                    r.getRoleDescription(),
                    direct.getOrDefault(r.getId(), List.of()),
                    snapshots.getOrDefault(r.getId(), List.of()),
                    r.getStatus(),
                    r.getReviewerUserId(),
                    r.getCreatedRoleId(),
                    r.getCreatedAt().toInstant(ZoneOffset.UTC),
                    r.getReviewedAt() == null ? null : r.getReviewedAt().toInstant(ZoneOffset.UTC)))
        .toList();
  }

  /** 写入申请相关的全局操作记录，批准时附带实际创建的角色 ID。 */
  private void log(SessionUser actor, RoleCreationRequest r, String action) {
    logs.recordGlobalChange(
        actor,
        action,
        "状态 "
            + r.getStatus()
            + (r.getCreatedRoleId() == null ? "" : "，实际创建角色 ID " + r.getCreatedRoleId()),
        OperationLogTarget.ROLE_REQUEST,
        r.getId(),
        r.getRoleName());
  }
}
