package com.rbac2.unified.api.audit;

import com.rbac2.unified.api.audit.vo.OperationLogVO;
import com.rbac2.unified.service.port.audit.result.OperationLogResult;

/** 在 HTTP 接口模型与共用业务契约之间转换。 */
public final class AuditApiMapper {

  private AuditApiMapper() {}

  /** 将OperationLog用例结果转换为 HTTP 响应。 */
  public static OperationLogVO toVO(OperationLogResult result) {
    if (result == null) {
      return null;
    }
    return new OperationLogVO(
        result.id(),
        result.occurredAt(),
        result.actorName(),
        result.action(),
        result.targetNames(),
        result.detail(),
        result.result());
  }

}
