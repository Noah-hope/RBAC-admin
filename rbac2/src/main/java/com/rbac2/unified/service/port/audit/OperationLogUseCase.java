package com.rbac2.unified.service.port.audit;

import com.rbac2.unified.service.shared.SessionUser;

/** 定义记录失败操作的审计用例。 */
public interface OperationLogUseCase {
  /**
   * 在独立事务中记录失败的管理操作，业务事务回滚后仍然保留。
   *
   * @param actor 操作人
   * @param method HTTP 方法
   * @param path 请求路径，同时作为对象名称
   * @param reason 失败原因
   */
  void recordFailure(SessionUser actor, String method, String path, String reason);
}
