package com.rbac2.unified.service.ddd.request;

import com.rbac2.unified.service.ddd.application.request.PermissionRequestApplicationService;
import com.rbac2.unified.service.ddd.domain.request.ReviewDecision;
import com.rbac2.unified.service.ddd.shared.DddResponses;
import com.rbac2.unified.service.port.request.PermissionRequestUseCase;
import com.rbac2.unified.service.port.request.command.ReviewPermissionRequestCommand;
import com.rbac2.unified.service.port.request.command.SubmitPermissionRequestCommand;
import com.rbac2.unified.service.port.request.query.ListPermissionRequestsQuery;
import com.rbac2.unified.service.port.request.result.PermissionRequestResult;
import com.rbac2.unified.service.port.request.result.RequestablePermissionsResult;
import com.rbac2.unified.service.port.shared.result.PageResult;
import com.rbac2.unified.service.shared.SessionUser;
import lombok.RequiredArgsConstructor;
import org.springframework.context.annotation.Profile;
import org.springframework.stereotype.Service;
import static com.rbac2.unified.service.ddd.shared.DddBoundary.call;
import static com.rbac2.unified.service.ddd.shared.DddBoundary.operator;
import static com.rbac2.unified.service.ddd.shared.DddBoundary.requestStatus;
import static com.rbac2.unified.service.ddd.shared.DddResponses.page;
import static com.rbac2.unified.service.ddd.shared.DddResponses.permissionRequest;
import static com.rbac2.unified.service.ddd.shared.DddResponses.requestablePermissions;

/** 接入 DDD 业务用例，保持 PermissionRequestUseCase 的共用接口契约。 */
@Service
@Profile("ddd")
@RequiredArgsConstructor
public class DddPermissionRequestService implements PermissionRequestUseCase {

  private final PermissionRequestApplicationService requests;

  /** {@inheritDoc} */
  @Override
  public RequestablePermissionsResult requestable(SessionUser actor) {
    return call(() -> requestablePermissions(requests.requestable(operator(actor))));
  }

  /** {@inheritDoc} */
  @Override
  public PermissionRequestResult submit(SessionUser actor, SubmitPermissionRequestCommand input) {
    return call(() -> permissionRequest(requests.submit(operator(actor), input.getPermissionId(), input.getReason())));
  }

  /** {@inheritDoc} */
  @Override
  public PageResult<PermissionRequestResult> list(SessionUser actor, ListPermissionRequestsQuery query) {
    String mode = query.mode();
    String status = query.status();
    int page = query.page();
    int size = query.size();
    return call(() -> page(requests.list(operator(actor), "REVIEW".equals(mode), requestStatus(status), page, size), DddResponses::permissionRequest));
  }

  /** {@inheritDoc} */
  @Override
  public PermissionRequestResult get(SessionUser actor, long id) {
    return call(() -> permissionRequest(requests.get(operator(actor), id)));
  }

  /** {@inheritDoc} */
  @Override
  public PermissionRequestResult withdraw(SessionUser actor, long id) {
    return call(() -> permissionRequest(requests.withdraw(operator(actor), id)));
  }

  /** {@inheritDoc} */
  @Override
  public PermissionRequestResult review(SessionUser actor, long id, ReviewPermissionRequestCommand input) {
    return call(() -> permissionRequest(requests.review(operator(actor), id, ReviewDecision.valueOf(input.decision()), input.roleId())));
  }
}
