package com.rbac2.unified.service.port.audit.query;

import java.time.Instant;

/** 按操作时的姓名或账号、用户 ID、对象摘要和时间组合筛选。时间范围含首尾。 */
public record ListAuditLogsQuery(
    String actor,
    Long actorId,
    String target,
    Instant from,
    Instant to,
    long page,
    int pageSize) {
  /** 避免输出姓名、账号和查询内容。 */
  @Override
  public String toString() {
    return "ListAuditLogsQuery[已隐藏]";
  }
}
