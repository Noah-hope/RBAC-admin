package com.rbac2.unified.service.ddd.application.request;

import static com.rbac2.unified.service.shared.ManagementFailure.Reason.NOT_FOUND;

import com.rbac2.unified.service.ddd.application.constraint.ConstraintResultMapper;
import com.rbac2.unified.service.ddd.application.role.RoleResultMapper;
import com.rbac2.unified.service.ddd.domain.model.AuthorizationConstraints;
import com.rbac2.unified.service.ddd.domain.model.AuthorizationConstraints.Snapshot;
import com.rbac2.unified.service.ddd.domain.model.AuthorizationRule;
import com.rbac2.unified.service.ddd.domain.model.DomainPage;
import com.rbac2.unified.service.ddd.domain.model.ManagementRole;
import com.rbac2.unified.service.ddd.domain.model.PermissionCatalog;
import com.rbac2.unified.service.ddd.domain.model.RequestStatus;
import com.rbac2.unified.service.ddd.domain.model.ReviewDecision;
import com.rbac2.unified.service.ddd.domain.model.Role;
import com.rbac2.unified.service.ddd.domain.model.RoleConfiguration;
import com.rbac2.unified.service.ddd.domain.model.RoleCreationRequest;
import com.rbac2.unified.service.ddd.domain.model.RoleHierarchy;
import com.rbac2.unified.service.ddd.domain.model.User;
import com.rbac2.unified.service.ddd.domain.repository.AuthorizationRuleRepository;
import com.rbac2.unified.service.ddd.domain.repository.DepartmentRepository;
import com.rbac2.unified.service.ddd.domain.repository.PermissionRepository;
import com.rbac2.unified.service.ddd.domain.repository.RoleCreationRequestRepository;
import com.rbac2.unified.service.ddd.domain.repository.RoleRepository;
import com.rbac2.unified.service.ddd.domain.repository.UserRepository;
import com.rbac2.unified.service.port.audit.gateway.OperationLogWriter;
import com.rbac2.unified.service.port.audit.gateway.OperationLogWriter.Target;
import com.rbac2.unified.service.port.request.RoleCreationRequestUseCase;
import com.rbac2.unified.service.port.request.command.ReviewRoleCreationCommand;
import com.rbac2.unified.service.port.request.query.ListRoleCreationRequestsQuery;
import com.rbac2.unified.service.port.request.result.RequestInheritedRoleResult;
import com.rbac2.unified.service.port.request.result.RoleCreationDetailsResult;
import com.rbac2.unified.service.port.request.result.RoleCreationRequestResult;
import com.rbac2.unified.service.port.role.command.ConfigureRoleCommand;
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
import java.util.TreeSet;
import java.util.stream.Collectors;
import lombok.RequiredArgsConstructor;
import org.springframework.context.annotation.Profile;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * 应用服务：角色创建申请的提交、查询和审核。
 *
 * <p>审批通过时，根据最新继承关系和权限目录创建业务角色，校验授权约束，
 * 并写入「新增角色」记录。角色、关联、审批结果和操作记录在同一事务中保存，创建失败时整个事务回滚，申请保持待审核。
 */
@Service
@Profile("ddd")
@RequiredArgsConstructor
public class DddRoleCreationRequestService implements RoleCreationRequestUseCase {
  private final DepartmentRepository departments;
  private final RoleCreationRequestRepository requests;
  private final RoleRepository roles;
  private final PermissionRepository permissions;
  private final UserRepository users;
  private final OperationLogWriter recorder;
  private final AuthorizationRuleRepository rules;
  private final ConstraintResultMapper constraintMapper;
  private final AuthorizationConstraints policy = new AuthorizationConstraints();

  /** 部门管理员提交角色创建申请；提交不会创建角色，也不改变任何用户的权限。 */
  @Override
  @Transactional
  public RoleCreationRequestResult submit(SessionUser actor, ConfigureRoleCommand input) {
    RoleConfiguration configuration = RoleConfiguration.of(input.getName(), input.getDescription(),
        input.getPermissionIds(), input.getInheritedRoleIds());
    RoleCreationRequest.requireApplicant(ManagementRole.valueOf(actor.managementRole()));
    RoleHierarchy hierarchy = roles.loadHierarchy();
    RoleCreationRequest request =
        RoleCreationRequest.submit(
            actor.id(), configuration, hierarchy, permissions.loadCatalog());
    requests.save(request);
    record(actor, request, "提交角色创建申请");
    return views(List.of(request), hierarchy).getFirst();
  }

  /** 分页查询申请：部门管理员只看本人提交的，总管理员看全部。 */
  @Override
  @Transactional(readOnly = true)
  public PageResult<RoleCreationRequestResult> list(SessionUser actor, ListRoleCreationRequestsQuery query) {
    RequestStatus status = query.status() == null ? null : RequestStatus.valueOf(query.status());
    int page = query.page();
    int pageSize = query.size();
    actor.requireAdministrator();
    DomainPage<RoleCreationRequest> found =
        requests.search(actor.totalAdmin() ? null : actor.id(), status, page, pageSize);
    return new PageResult<>(
        views(found.items(), roles.loadHierarchy()), page, pageSize, found.total());
  }

  /** 查看申请详情：提交者本人或总管理员可见，有效权限按父角色当前配置计算；有父角色已删除时不提供预览。 */
  @Override
  @Transactional(readOnly = true)
  public RoleCreationDetailsResult get(SessionUser actor, long requestId) {
    RoleCreationRequest request = require(requestId);
    if (!actor.totalAdmin() && !request.isAppliedBy(actor.id())) throw notFound();
    RoleHierarchy hierarchy = roles.loadHierarchy();
    PermissionCatalog catalog = permissions.loadCatalog();
    return new RoleCreationDetailsResult(
        views(List.of(request), hierarchy).getFirst(),
        request
            .previewIn(hierarchy)
            .map(preview -> RoleResultMapper.effectivePermissions(preview, hierarchy, catalog))
            .orElse(null));
  }

  /** 总管理员审核申请：通过时按提交的最终配置实际创建角色，拒绝时不创建角色；都不会给员工分配角色。 */
  @Override
  @Transactional
  public RoleCreationRequestResult review(SessionUser actor, long requestId, ReviewRoleCreationCommand input) {
    ReviewDecision decision = ReviewDecision.valueOf(input.decision());
    actor.requireTotalAdmin();
    rules.lockChanges();
    RoleCreationRequest request = require(requestId);
    request.ensurePending();
    if (decision == ReviewDecision.APPROVE) {
      ConfigureRoleCommand approved = input.role();
      RoleConfiguration configuration = RoleConfiguration.of(approved.getName(), approved.getDescription(),
          approved.getPermissionIds(), approved.getInheritedRoleIds());
      RoleHierarchy hierarchy = roles.loadHierarchy();
      Role role = Role.createBusiness(configuration, hierarchy, permissions.loadCatalog());
      roles.save(role);
      validateConstraints(actor, false);
      recorder.recordGlobal(
          actor,
          "新增角色",
          "配置直接权限 ID "
              + new TreeSet<>(approved.getPermissionIds())
              + "，继承角色 "
              + roleNames(hierarchy, approved.getInheritedRoleIds()),
          new Target("ROLE", role.getId(), role.getName()));
      request.approve(role.getId(), actor.id());
    } else {
      request.reject(actor.id());
    }
    requests.save(request);
    record(actor, request, "审核角色创建申请");
    return views(List.of(request), roles.loadHierarchy()).getFirst();
  }

  /** 读取申请，不存在时为 NOT_FOUND。 */
  private RoleCreationRequest require(long requestId) {
    return requests.findById(requestId).orElseThrow(this::notFound);
  }

  /** 写入全局操作记录。 */
  private void record(SessionUser actor, RoleCreationRequest request, String action) {
    recorder.recordGlobal(
        actor,
        action,
        "状态 "
            + request.getStatus().name()
            + (request.getCreatedRoleId() == null
                ? ""
                : "，实际创建角色 ID " + request.getCreatedRoleId()),
        new Target("ROLE_REQUEST", request.getId(), request.getRoleName()));
  }

  /** 组装申请结果；父角色快照按当前继承图标出是否仍存在。 */
  private List<RoleCreationRequestResult> views(
      List<RoleCreationRequest> rows, RoleHierarchy hierarchy) {
    if (rows.isEmpty()) return List.of();
    Map<Long, String> names =
        users
            .findAllById(
                rows.stream().map(RoleCreationRequest::getApplicantUserId).distinct().toList())
            .stream()
            .collect(Collectors.toMap(User::getId, User::getName));
    return rows.stream()
        .map(
            r ->
                new RoleCreationRequestResult(
                    r.getId(),
                    r.getApplicantUserId(),
                    names.get(r.getApplicantUserId()),
                    r.getRoleName(),
                    r.getRoleDescription(),
                    List.copyOf(r.getPermissionIds()),
                    r.getParentRoles().stream()
                        .map(
                            p ->
                                new RequestInheritedRoleResult(
                                    p.roleId(), p.name(), hierarchy.contains(p.roleId())))
                        .toList(),
                    r.getStatus().name(),
                    r.getReviewerUserId(),
                    r.getCreatedRoleId(),
                    utc(r.getCreatedAt()),
                    utc(r.getReviewedAt())))
        .toList();
  }

  /** 申请不存在或不可见。 */
  private ManagementFailure notFound() {
    return new ManagementFailure(NOT_FOUND, "申请不存在。");
  }

  /** 按角色编号排序，保持新增角色审计的名称与编号格式。 */
  private static String roleNames(RoleHierarchy hierarchy, Collection<Long> ids) {
    return ids.isEmpty()
        ? "无"
        : RoleResultMapper.refs(hierarchy, ids).stream()
            .map(role -> role.name() + "（ID=" + role.id() + "）")
            .collect(Collectors.joining("、"));
  }

  /** 构造资源不存在的业务异常。 */

  /** 将申请时间按 UTC 转为时间点，待审核时保留空值。 */
  private static Instant utc(LocalDateTime time) {
    return time == null ? null : time.toInstant(ZoneOffset.UTC);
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
}
