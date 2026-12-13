package com.rbac2.unified.service.fullpower.application.request;

import com.rbac2.unified.service.fullpower.application.role.RoleViews;
import com.rbac2.unified.service.fullpower.domain.request.PermissionRequestRepository.Applicant;
import com.rbac2.unified.service.fullpower.domain.request.PermissionRequestRepository.Request;
import com.rbac2.unified.service.fullpower.domain.request.PermissionRequestRepository.Selection;
import com.rbac2.unified.service.fullpower.domain.request.PermissionRequestRepository;
import com.rbac2.unified.service.fullpower.domain.request.PermissionRequests.Details;
import com.rbac2.unified.service.fullpower.domain.request.PermissionRequests.Group;
import com.rbac2.unified.service.fullpower.domain.request.PermissionRequests.Review;
import com.rbac2.unified.service.fullpower.domain.request.PermissionRequests;
import com.rbac2.unified.service.fullpower.domain.role.RoleRepository.Permission;
import com.rbac2.unified.service.fullpower.domain.role.RoleRepository.Snapshot;
import com.rbac2.unified.service.fullpower.domain.role.RoleRepository;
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
import com.rbac2.unified.service.shared.SessionUser;
import java.util.List;
import java.util.Map;
import lombok.RequiredArgsConstructor;
import org.springframework.context.annotation.Primary;
import org.springframework.context.annotation.Profile;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** 权限申请目录、本人操作和审核事务的独立入口。 */
@Service
@Primary
@Profile("fullpower")
@RequiredArgsConstructor
public class FullPowerPermissionRequestService implements PermissionRequestUseCase {
  private final PermissionRequestCatalogService catalog;
  private final PermissionRequestRepository requests;
  private final RoleRepository roles;

  /** 按应用、菜单列出实际可以申请的权限。 */
  @Override
  @Transactional(readOnly = true)
  public RequestablePermissionsResult requestable(SessionUser actor) {
    List<Group> available = catalog.forActor(actor).available();
    return new RequestablePermissionsResult(requests.applications().stream().map(app -> {
      List<RequestGroupResult> groups = available.stream().filter(group -> group.menu().applicationId() == app.id())
          .map(group -> new RequestGroupResult(summary(group.menu()), group.choices().stream().map(this::summary).toList()))
          .toList();
      return new RequestApplicationResult(app.id(), app.name(), app.code(), groups);
    }).toList());
  }

  /** 检查菜单、重复申请及管理职责后登记。 */
  @Override
  @Transactional
  public PermissionRequestResult submit(SessionUser actor, SubmitPermissionRequestCommand input) {
    return view(catalog.forActor(actor).submit(input.getPermissionId(), input.getReason()), null);
  }

  /** 按本人或审核范围分页查询。 */
  @Override
  @Transactional(readOnly = true)
  public PageResult<PermissionRequestResult> list(SessionUser actor, ListPermissionRequestsQuery query) {
    boolean review = "REVIEW".equals(query.mode());
    Selection selected = catalog.forActor(actor).list(review, query.status(), query.page(), query.size());
    Map<Long, Applicant> applicants = requests.applicants(selected.items().stream().map(Request::applicant).distinct().toList());
    Snapshot graph = roles.snapshot();
    return new PageResult<>(selected.items().stream().map(request -> view(request,
        applicants.get(request.applicant()), PermissionRequests.permission(graph, request.permission()), null)).toList(),
        query.page(), query.size(), selected.total());
  }

  /** 有权审核的管理员可查看批准角色及额外权限。 */
  @Override
  @Transactional(readOnly = true)
  public PermissionRequestResult get(SessionUser actor, long id) {
    Review review = catalog.forActor(actor).details(id);
    RoleViews views = new RoleViews(roles, review.graph());
    List<ApprovalOptionResult> options = review.candidates() == null ? null : review.candidates().stream()
        .map(candidate -> new ApprovalOptionResult(views.details(candidate.role()),
            candidate.extra().isEmpty(), candidate.extra())).toList();
    return view(review.details(), options);
  }

  /** 申请人可撤回尚待审核的申请。 */
  @Override
  @Transactional
  public PermissionRequestResult withdraw(SessionUser actor, long id) {
    return view(catalog.forActor(actor).withdraw(id), null);
  }

  /** 批准角色通过约束检查后才写审核结果，冲突时回滚角色关联及签名。 */
  @Override
  @Transactional
  public PermissionRequestResult review(SessionUser actor, long id, ReviewPermissionRequestCommand input) {
    return view(catalog.forActor(actor).review(id, input.decision(), input.roleId()), null);
  }

  private PermissionRequestResult view(Details details, List<ApprovalOptionResult> candidates) {
    return view(details.request(), details.applicant(), details.target(), candidates);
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
}
