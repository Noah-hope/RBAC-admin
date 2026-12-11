package com.rbac2.unified.service.ddd.audit;

import com.rbac2.unified.service.ddd.application.audit.OperationLogApplicationService;
import com.rbac2.unified.service.port.audit.OperationLogQueryUseCase;
import com.rbac2.unified.service.port.audit.query.ListOperationLogsQuery;
import com.rbac2.unified.service.port.audit.result.OperationLogResult;
import com.rbac2.unified.service.port.shared.result.PageResult;
import com.rbac2.unified.service.shared.SessionUser;
import lombok.RequiredArgsConstructor;
import org.springframework.context.annotation.Profile;
import org.springframework.stereotype.Service;
import static com.rbac2.unified.service.ddd.shared.DddBoundary.call;
import static com.rbac2.unified.service.ddd.shared.DddBoundary.operator;

/** 接入 DDD 业务用例，保持 OperationLogQueryUseCase 的共用接口契约。 */
@Service
@Profile("ddd")
@RequiredArgsConstructor
public class DddOperationLogQueryService implements OperationLogQueryUseCase {

  private final OperationLogApplicationService logs;

  /** {@inheritDoc} */
  @Override
  public PageResult<OperationLogResult> list(SessionUser actor, ListOperationLogsQuery query) {
    return call(() -> logs.list(operator(actor), query.keyword(), query.page(), query.pageSize()));
  }
}
