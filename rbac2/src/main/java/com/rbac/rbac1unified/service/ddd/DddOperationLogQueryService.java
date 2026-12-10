package com.rbac.rbac1unified.service.ddd;

import static com.rbac.rbac1unified.service.ddd.DddBoundary.call;
import static com.rbac.rbac1unified.service.ddd.DddBoundary.operator;
import static com.rbac.rbac1unified.service.ddd.DddResponses.page;

import com.rbac.rbac1unified.service.OperationLogQueryService;
import com.rbac.rbac1unified.service.SessionUser;
import com.rbac.rbac1unified.service.ddd.application.audit.OperationLogApplicationService;
import com.rbac.rbac1unified.vo.OperationLogVO;
import com.rbac.rbac1unified.vo.PageVO;
import lombok.RequiredArgsConstructor;
import org.springframework.context.annotation.Profile;
import org.springframework.stereotype.Service;

/** 接入 DDD 业务用例，保持 OperationLogQueryService 的共用接口契约。 */
@Service
@Profile("ddd")
@RequiredArgsConstructor
public class DddOperationLogQueryService implements OperationLogQueryService {

  private final OperationLogApplicationService logs;

  /** {@inheritDoc} */
  @Override
  public PageVO<OperationLogVO> list(SessionUser actor, int page, int pageSize, String keyword) {
    return call(() -> page(logs.list(operator(actor), keyword, page, pageSize), DddResponses::operationLog));
  }
}
