package com.rbac2.unified.service.ddd.request;

import com.rbac2.unified.service.ddd.application.request.RoleCreationRequestApplicationService;
import com.rbac2.unified.service.ddd.domain.request.ReviewDecision;
import com.rbac2.unified.service.ddd.shared.DddResponses;
import com.rbac2.unified.service.port.request.RoleCreationRequestUseCase;
import com.rbac2.unified.service.port.request.command.ReviewRoleCreationCommand;
import com.rbac2.unified.service.port.request.query.ListRoleCreationRequestsQuery;
import com.rbac2.unified.service.port.request.result.RoleCreationDetailsResult;
import com.rbac2.unified.service.port.request.result.RoleCreationRequestResult;
import com.rbac2.unified.service.port.role.command.ConfigureRoleCommand;
import com.rbac2.unified.service.port.shared.result.PageResult;
import com.rbac2.unified.service.shared.SessionUser;
import lombok.RequiredArgsConstructor;
import org.springframework.context.annotation.Profile;
import org.springframework.stereotype.Service;
import static com.rbac2.unified.service.ddd.shared.DddBoundary.call;
import static com.rbac2.unified.service.ddd.shared.DddBoundary.operator;
import static com.rbac2.unified.service.ddd.shared.DddBoundary.requestStatus;
import static com.rbac2.unified.service.ddd.shared.DddBoundary.roleCommand;
import static com.rbac2.unified.service.ddd.shared.DddResponses.page;
import static com.rbac2.unified.service.ddd.shared.DddResponses.roleCreationDetails;
import static com.rbac2.unified.service.ddd.shared.DddResponses.roleCreationRequest;

/** 接入 DDD 业务用例，保持 RoleCreationRequestUseCase 的共用接口契约。 */
@Service
@Profile("ddd")
@RequiredArgsConstructor
public class DddRoleCreationRequestService implements RoleCreationRequestUseCase {

  private final RoleCreationRequestApplicationService requests;

  /** {@inheritDoc} */
  @Override
  public RoleCreationRequestResult submit(SessionUser actor, ConfigureRoleCommand input) {
    return call(() -> roleCreationRequest(requests.submit(operator(actor), roleCommand(input))));
  }

  /** {@inheritDoc} */
  @Override
  public PageResult<RoleCreationRequestResult> list(SessionUser actor, ListRoleCreationRequestsQuery query) {
    String status = query.status();
    int page = query.page();
    int size = query.size();
    return call(() -> page(requests.list(operator(actor), requestStatus(status), page, size), DddResponses::roleCreationRequest));
  }

  /** {@inheritDoc} */
  @Override
  public RoleCreationDetailsResult get(SessionUser actor, long id) {
    return call(() -> roleCreationDetails(requests.get(operator(actor), id)));
  }

  /** {@inheritDoc} */
  @Override
  public RoleCreationRequestResult review(SessionUser actor, long id, ReviewRoleCreationCommand input) {
    return call(() -> roleCreationRequest(requests.review(operator(actor), id, ReviewDecision.valueOf(input.decision()), input.role() == null ? null : roleCommand(input.role()))));
  }
}
