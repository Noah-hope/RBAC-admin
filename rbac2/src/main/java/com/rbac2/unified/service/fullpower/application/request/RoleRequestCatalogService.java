package com.rbac2.unified.service.fullpower.application.request;

import static com.rbac2.unified.service.shared.ManagementFailure.Reason.NOT_FOUND;

import com.rbac2.unified.service.fullpower.domain.collaboration.RoleCreationRequestDependencies;
import com.rbac2.unified.service.fullpower.domain.collaboration.RoleDependencies;
import com.rbac2.unified.service.fullpower.domain.gateway.AuthorizationChanges;
import com.rbac2.unified.service.fullpower.domain.gateway.PendingPermissionRequests;
import com.rbac2.unified.service.fullpower.domain.model.Permission;
import com.rbac2.unified.service.fullpower.domain.model.PermissionSettlement;
import com.rbac2.unified.service.fullpower.domain.model.RoleConfiguration;
import com.rbac2.unified.service.fullpower.domain.model.RoleCreationRequest;
import com.rbac2.unified.service.fullpower.domain.model.RoleCreationRequest.Details;
import com.rbac2.unified.service.fullpower.domain.model.RoleCreationRequest.Entry;
import com.rbac2.unified.service.fullpower.domain.model.RoleCreationRequest.Page;
import com.rbac2.unified.service.fullpower.domain.model.RoleCreationRequest.Preview;
import com.rbac2.unified.service.fullpower.domain.model.RoleHierarchy.Snapshot;
import com.rbac2.unified.service.fullpower.domain.repository.RoleRepository;
import com.rbac2.unified.service.fullpower.domain.repository.RoleRequestRepository;
import com.rbac2.unified.service.port.audit.gateway.OperationLogWriter;
import com.rbac2.unified.service.port.request.query.ListRoleCreationRequestsQuery;
import com.rbac2.unified.service.port.request.result.RequestInheritedRoleResult;
import com.rbac2.unified.service.port.request.result.RoleCreationDetailsResult;
import com.rbac2.unified.service.port.request.result.RoleCreationRequestResult;
import com.rbac2.unified.service.port.role.result.EffectivePermissionResult;
import com.rbac2.unified.service.port.shared.result.PageResult;
import com.rbac2.unified.service.port.shared.result.RoleRefResult;
import com.rbac2.unified.service.shared.ManagementFailure;
import com.rbac2.unified.service.shared.SessionUser;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Map;
import lombok.RequiredArgsConstructor;
import org.springframework.context.annotation.Profile;
import org.springframework.stereotype.Service;

/** 为角色申请装配申请仓储和审批使用的角色配置能力。 */
@Service
@Profile("fullpower")
@RequiredArgsConstructor
public class RoleRequestCatalogService {
  private final RoleRequestRepository requests;
  private final RoleRepository roles;
  private final PendingPermissionRequests pending;
  private final AuthorizationChanges constraints;
  private final OperationLogWriter audit;

  /** 组装申请的协作端口。 */
  public RoleCreationRequestDependencies dependencies() {
    return new RoleCreationRequestDependencies(requests,
        new RoleDependencies(roles, constraints, new PermissionSettlement(pending), audit));
  }

  /** 加载申请并绑定当前协作端口。 */
  public RoleCreationRequest load(long id) {
    return requests.find(id).orElseThrow(() -> new ManagementFailure(NOT_FOUND, "申请不存在。"))
        .attach(dependencies());
  }

  /** 审核前先锁定授权变更，再读取申请。 */
  public RoleCreationRequest forReview(long id) {
    constraints.lockChanges();
    return load(id);
  }

  /** 创建保留父角色快照的申请。 */
  public RoleCreationRequest draft(SessionUser actor, RoleConfiguration input) {
    return RoleCreationRequest.create(actor, input, dependencies());
  }

  /** 一次查询本页所有申请人姓名。 */
  public PageResult<RoleCreationRequestResult> toResult(Page page, ListRoleCreationRequestsQuery query) {
    List<RoleCreationRequest> items = page.selection().items();
    Map<Long, String> names = requests.applicantNames(items.stream()
        .map(RoleCreationRequest::applicantUserId).distinct().toList());
    return new PageResult<>(items.stream().map(request -> view(request, page.snapshot(), names)).toList(),
        query.page(), query.size(), page.selection().total());
  }

  /** 映射原配置和当前有效权限。 */
  public RoleCreationDetailsResult toResult(Details details) {
    return new RoleCreationDetailsResult(toResult(details.entry()), details.effective() == null ? null
        : details.effective().stream().map(this::permission).toList());
  }

  private RoleCreationRequestResult view(RoleCreationRequest request, Snapshot snapshot, Map<Long, String> names) {
    List<RequestInheritedRoleResult> parents = request.parentRoles().stream()
        .map(parent -> new RequestInheritedRoleResult(parent.id(), parent.name(), snapshot.roles().containsKey(parent.id())))
        .toList();
    return new RoleCreationRequestResult(request.id(), request.applicantUserId(), names.get(request.applicantUserId()), request.roleName(),
        request.roleDescription(), request.permissionIds().stream().sorted().toList(), parents, request.status().name(), request.reviewerUserId(),
        request.createdRoleId(), request.createdAt().toInstant(ZoneOffset.UTC),
        request.reviewedAt() == null ? null : request.reviewedAt().toInstant(ZoneOffset.UTC));
  }

  /** 映射单条申请和申请人姓名。 */
  public RoleCreationRequestResult toResult(Entry entry) {
    return view(entry.request(), entry.snapshot(), requests.applicantNames(List.of(entry.request().applicantUserId())));
  }

  private EffectivePermissionResult permission(Preview preview) {
    Permission p = preview.permission();
    return new EffectivePermissionResult(p.id(), p.applicationId(), p.name(), p.code(), p.type(), p.parentId(),
        preview.acquisition().name(), preview.sources().stream().map(role -> new RoleRefResult(role.id(), role.name())).toList());
  }
}
