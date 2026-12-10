package com.rbac.rbac1unified.service.ddd;

import static com.rbac.rbac1unified.service.ddd.DddBoundary.operator;
import static com.rbac.rbac1unified.service.ddd.DddBoundary.run;

import com.rbac.rbac1unified.service.OperationLogService;
import com.rbac.rbac1unified.service.SessionUser;
import com.rbac.rbac1unified.service.ddd.application.shared.OperationRecorder;
import lombok.RequiredArgsConstructor;
import org.springframework.context.annotation.Profile;
import org.springframework.stereotype.Service;

/** 接入 DDD 业务用例，保持 OperationLogService 的共用接口契约。 */
@Service
@Profile("ddd")
@RequiredArgsConstructor
public class DddOperationLogService implements OperationLogService {

  private final OperationRecorder recorder;

  /** {@inheritDoc} */
  @Override
  public void recordFailure(SessionUser actor, String method, String path, String reason) {
    run(() -> recorder.recordFailure(operator(actor), method, path, reason));
  }
}
