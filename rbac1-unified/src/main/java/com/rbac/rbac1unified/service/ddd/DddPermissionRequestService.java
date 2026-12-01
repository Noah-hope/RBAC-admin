package com.rbac.rbac1unified.service.ddd;

import static com.rbac.rbac1unified.service.ddd.DddBoundary.call;
import static com.rbac.rbac1unified.service.ddd.DddBoundary.operator;
import static com.rbac.rbac1unified.service.ddd.DddBoundary.requestStatus;
import static com.rbac.rbac1unified.service.ddd.DddResponses.page;
import static com.rbac.rbac1unified.service.ddd.DddResponses.permissionRequest;
import static com.rbac.rbac1unified.service.ddd.DddResponses.requestablePermissions;

import com.rbac.rbac1unified.dto.PermissionRequestDTO;
import com.rbac.rbac1unified.dto.PermissionReviewDTO;
import com.rbac.rbac1unified.service.PermissionRequestService;
import com.rbac.rbac1unified.service.SessionUser;
import com.rbac.rbac1unified.service.ddd.application.request.PermissionRequestApplicationService;
import com.rbac.rbac1unified.service.ddd.domain.request.ReviewDecision;
import com.rbac.rbac1unified.vo.PageVO;
import com.rbac.rbac1unified.vo.PermissionRequestVO;
import com.rbac.rbac1unified.vo.RequestablePermissionsVO;
import lombok.RequiredArgsConstructor;
import org.springframework.context.annotation.Profile;
import org.springframework.stereotype.Service;

/** 接入 DDD 业务用例，保持 PermissionRequestService 的共用接口契约。 */
@Service
@Profile("ddd")
@RequiredArgsConstructor
public class DddPermissionRequestService implements PermissionRequestService {

  private final PermissionRequestApplicationService requests;

  /** {@inheritDoc} */
  @Override
  public RequestablePermissionsVO requestable(SessionUser actor) {
    return call(() -> requestablePermissions(requests.requestable(operator(actor))));
  }

  /** {@inheritDoc} */
  @Override
  public PermissionRequestVO submit(SessionUser actor, PermissionRequestDTO input) {
    return call(() -> permissionRequest(requests.submit(operator(actor), input.getPermissionId(), input.getReason())));
  }

  /** {@inheritDoc} */
  @Override
  public PageVO<PermissionRequestVO> list(
      SessionUser actor, String mode, String status, int page, int size) {
    return call(() -> page(requests.list(operator(actor), "REVIEW".equals(mode), requestStatus(status), page, size), DddResponses::permissionRequest));
  }

  /** {@inheritDoc} */
  @Override
  public PermissionRequestVO get(SessionUser actor, long id) {
    return call(() -> permissionRequest(requests.get(operator(actor), id)));
  }

  /** {@inheritDoc} */
  @Override
  public PermissionRequestVO withdraw(SessionUser actor, long id) {
    return call(() -> permissionRequest(requests.withdraw(operator(actor), id)));
  }

  /** {@inheritDoc} */
  @Override
  public PermissionRequestVO review(SessionUser actor, long id, PermissionReviewDTO input) {
    return call(() -> permissionRequest(requests.review(operator(actor), id, ReviewDecision.valueOf(input.decision()), input.roleId())));
  }
}
