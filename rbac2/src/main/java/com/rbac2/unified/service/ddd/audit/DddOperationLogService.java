package com.rbac2.unified.service.ddd.audit;

import com.rbac2.unified.service.ddd.application.shared.OperationRecorder;
import com.rbac2.unified.service.port.audit.OperationLogUseCase;
import com.rbac2.unified.service.shared.SessionUser;
import lombok.RequiredArgsConstructor;
import org.springframework.context.annotation.Profile;
import org.springframework.stereotype.Service;
import static com.rbac2.unified.service.ddd.shared.DddBoundary.operator;
import static com.rbac2.unified.service.ddd.shared.DddBoundary.run;

/** 接入 DDD 业务用例，保持 OperationLogUseCase 的共用接口契约。 */
@Service
@Profile("ddd")
@RequiredArgsConstructor
public class DddOperationLogService implements OperationLogUseCase {

  private final OperationRecorder recorder;

  /** {@inheritDoc} */
  @Override
  public void recordFailure(SessionUser actor, String method, String path, String reason) {
    run(() -> recorder.recordFailure(operator(actor), method, path, reason));
  }
}
