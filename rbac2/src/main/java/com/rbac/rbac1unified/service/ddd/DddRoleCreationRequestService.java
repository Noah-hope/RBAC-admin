package com.rbac.rbac1unified.service.ddd;

import static com.rbac.rbac1unified.service.ddd.DddBoundary.call;
import static com.rbac.rbac1unified.service.ddd.DddBoundary.operator;
import static com.rbac.rbac1unified.service.ddd.DddBoundary.requestStatus;
import static com.rbac.rbac1unified.service.ddd.DddBoundary.roleCommand;
import static com.rbac.rbac1unified.service.ddd.DddResponses.page;
import static com.rbac.rbac1unified.service.ddd.DddResponses.roleCreationDetails;
import static com.rbac.rbac1unified.service.ddd.DddResponses.roleCreationRequest;

import com.rbac.rbac1unified.dto.RoleCreationReviewDTO;
import com.rbac.rbac1unified.dto.RoleDTO;
import com.rbac.rbac1unified.service.RoleCreationRequestService;
import com.rbac.rbac1unified.service.SessionUser;
import com.rbac.rbac1unified.service.ddd.application.request.RoleCreationRequestApplicationService;
import com.rbac.rbac1unified.service.ddd.domain.request.ReviewDecision;
import com.rbac.rbac1unified.vo.PageVO;
import com.rbac.rbac1unified.vo.RoleCreationDetailsVO;
import com.rbac.rbac1unified.vo.RoleCreationRequestVO;
import lombok.RequiredArgsConstructor;
import org.springframework.context.annotation.Profile;
import org.springframework.stereotype.Service;

/** 接入 DDD 业务用例，保持 RoleCreationRequestService 的共用接口契约。 */
@Service
@Profile("ddd")
@RequiredArgsConstructor
public class DddRoleCreationRequestService implements RoleCreationRequestService {

  private final RoleCreationRequestApplicationService requests;

  /** {@inheritDoc} */
  @Override
  public RoleCreationRequestVO submit(SessionUser actor, RoleDTO input) {
    return call(() -> roleCreationRequest(requests.submit(operator(actor), roleCommand(input))));
  }

  /** {@inheritDoc} */
  @Override
  public PageVO<RoleCreationRequestVO> list(SessionUser actor, String status, int page, int size) {
    return call(() -> page(requests.list(operator(actor), requestStatus(status), page, size), DddResponses::roleCreationRequest));
  }

  /** {@inheritDoc} */
  @Override
  public RoleCreationDetailsVO get(SessionUser actor, long id) {
    return call(() -> roleCreationDetails(requests.get(operator(actor), id)));
  }

  /** {@inheritDoc} */
  @Override
  public RoleCreationRequestVO review(SessionUser actor, long id, RoleCreationReviewDTO input) {
    return call(() -> roleCreationRequest(requests.review(operator(actor), id, ReviewDecision.valueOf(input.decision()), input.role() == null ? null : roleCommand(input.role()))));
  }
}
