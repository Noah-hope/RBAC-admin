package com.rbac2.unified.service.port.audit.result;

import com.rbac2.unified.service.port.audit.AuditOutcome;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/** 写入和查询共用的日志记录。接入应用特有的业务标识保留在 context 中。 */
public record AuditLogResult(
    Long id,
    String applicationCode,
    UUID requestId,
    Actor actor,
    Instant at,
    String type,
    String objectType,
    String objectId,
    String target,
    Map<String, Object> before,
    Map<String, Object> after,
    AuditOutcome result,
    Map<String, Object> context) {
  /** 账号、姓名和角色取操作时的快照，deleted 表示账号当前是否已删除。 */
  public record Actor(
      Long id,
      String username,
      String name,
      List<String> roles,
      boolean deleted) {
    /** 避免输出操作人资料。 */
    @Override
    public String toString() {
      return "Actor[已隐藏]";
    }
  }

  /** 避免输出操作人资料和业务数据。 */
  @Override
  public String toString() {
    return "AuditLogResult[已隐藏]";
  }
}
