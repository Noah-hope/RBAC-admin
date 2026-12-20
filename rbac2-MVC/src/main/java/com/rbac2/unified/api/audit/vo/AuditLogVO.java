package com.rbac2.unified.api.audit.vo;

import com.fasterxml.jackson.annotation.JsonInclude;
import com.rbac2.unified.service.port.audit.AuditOutcome;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/** 操作日志响应。已知的课程范围标识同时在顶层返回。 */
@JsonInclude(JsonInclude.Include.NON_NULL)
public record AuditLogVO(
    Long id,
    String applicationCode,
    UUID requestId,
    ActorVO actor,
    Instant at,
    String type,
    String objectType,
    String objectId,
    String target,
    Map<String, Object> before,
    Map<String, Object> after,
    AuditOutcome result,
    Map<String, Object> context,
    String termId,
    String courseId,
    String classId) {
  /** 操作时的用户信息和当前账号删除状态。 */
  public record ActorVO(
      Long id,
      String username,
      String name,
      List<String> roles,
      boolean deleted) {
    /** 避免输出操作人资料。 */
    @Override
    public String toString() {
      return "ActorVO[已隐藏]";
    }
  }

  /** 避免输出操作人资料和业务数据。 */
  @Override
  public String toString() {
    return "AuditLogVO[已隐藏]";
  }
}
