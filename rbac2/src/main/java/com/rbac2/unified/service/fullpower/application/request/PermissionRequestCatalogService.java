package com.rbac2.unified.service.fullpower.application.request;

import static com.rbac2.unified.service.shared.ManagementFailure.Reason.NOT_FOUND;

import com.rbac2.unified.service.fullpower.domain.collaboration.PermissionRequestDependencies;
import com.rbac2.unified.service.fullpower.domain.gateway.AuthorizationChanges;
import com.rbac2.unified.service.fullpower.domain.gateway.PendingPermissionRequests;
import com.rbac2.unified.service.fullpower.domain.model.DepartmentTree;
import com.rbac2.unified.service.fullpower.domain.model.Permission;
import com.rbac2.unified.service.fullpower.domain.model.PermissionRequest;
import com.rbac2.unified.service.fullpower.domain.model.PermissionRequest.Applicant;
import com.rbac2.unified.service.fullpower.domain.model.PermissionRequest.Choices;
import com.rbac2.unified.service.fullpower.domain.model.PermissionRequest.Details;
import com.rbac2.unified.service.fullpower.domain.model.PermissionRequest.Page;
import com.rbac2.unified.service.fullpower.domain.model.PermissionSettlement;
import com.rbac2.unified.service.fullpower.domain.repository.DepartmentRepository;
import com.rbac2.unified.service.fullpower.domain.repository.PermissionRequestRepository;
import com.rbac2.unified.service.fullpower.domain.repository.RoleRepository;
import com.rbac2.unified.service.port.audit.gateway.OperationLogWriter;
import com.rbac2.unified.service.port.permission.result.PermissionSummaryResult;
import com.rbac2.unified.service.port.request.query.ListPermissionRequestsQuery;
import com.rbac2.unified.service.port.request.result.ApprovalOptionResult;
import com.rbac2.unified.service.port.request.result.PermissionRequestResult;
import com.rbac2.unified.service.port.request.result.RequestApplicationResult;
import com.rbac2.unified.service.port.request.result.RequestGroupResult;
import com.rbac2.unified.service.port.request.result.RequestablePermissionsResult;
import com.rbac2.unified.service.port.shared.result.PageResult;
import com.rbac2.unified.service.shared.ManagementFailure;
import java.time.ZoneOffset;
import java.util.List;
import lombok.RequiredArgsConstructor;
import org.springframework.context.annotation.Profile;
import org.springframework.stereotype.Service;

/** 将申请与本次操作人、组织目录及授权端口绑定。 */
@Service
@Profile("fullpower")
@RequiredArgsConstructor
class PermissionRequestCatalogService {
  private final PermissionRequestRepository requests;
  private final PendingPermissionRequests permissions;
  private final RoleRepository roles;
  private final DepartmentRepository departments;
  private final AuthorizationChanges constraints;
  private final OperationLogWriter audit;

  /** 组装申请的协作端口。 */
  public PermissionRequestDependencies dependencies() {
    return new PermissionRequestDependencies(requests, permissions, roles, new DepartmentTree(departments),
        constraints, audit, new PermissionSettlement(permissions));
  }

  /** 加载申请并绑定当前协作端口。 */
  public PermissionRequest load(long id) {
    return requests.find(id).orElseThrow(() -> new ManagementFailure(NOT_FOUND, "申请不存在。"))
        .attach(dependencies());
  }

  /** 审核前先锁定授权变更，再读取申请。 */
  public PermissionRequest forReview(long id) {
    constraints.lockChanges();
    return load(id);
  }

  /** 创建待提交的权限申请。 */
  public PermissionRequest draft(long applicant, long permission, String reason) {
    return PermissionRequest.create(applicant, permission, reason, dependencies());
  }

  /** 按应用映射可申请的菜单。 */
  public RequestablePermissionsResult toResult(Choices available) {
    return new RequestablePermissionsResult(available.applications().stream().map(app -> {
      List<RequestGroupResult> groups = available.groups().stream().filter(group -> group.menu().applicationId() == app.id())
          .map(group -> new RequestGroupResult(summary(group.menu()), group.choices().stream().map(this::summary).toList()))
          .toList();
      return new RequestApplicationResult(app.id(), app.name(), app.code(), groups);
    }).toList());
  }

  /** 映射申请列表。 */
  public PageResult<PermissionRequestResult> toResult(Page selected, ListPermissionRequestsQuery query) {
    return new PageResult<>(selected.items().stream().map(item -> toResult(item, null)).toList(),
        query.page(), query.size(), selected.total());
  }

  /** 映射申请详情和可见的审批选项。 */
  public PermissionRequestResult toResult(Details details, List<ApprovalOptionResult> candidates) {
    return view(details.request(), details.applicant(), details.target(), candidates);
  }

  private PermissionSummaryResult summary(Permission permission) {
    return new PermissionSummaryResult(permission.id(), permission.applicationId(), permission.name(),
        permission.code(), permission.type(), permission.parentId());
  }

  private PermissionRequestResult view(PermissionRequest request, Applicant applicant, Permission permission,
                                       List<ApprovalOptionResult> candidates) {
    return new PermissionRequestResult(request.id(), request.applicantUserId(), applicant.name(), applicant.departmentId(),
        summary(permission), request.reason(), request.status().name(), request.reviewerUserId(), request.approvedRoleId(),
        request.createdAt().toInstant(ZoneOffset.UTC),
        request.reviewedAt() == null ? null : request.reviewedAt().toInstant(ZoneOffset.UTC), candidates);
  }
}
