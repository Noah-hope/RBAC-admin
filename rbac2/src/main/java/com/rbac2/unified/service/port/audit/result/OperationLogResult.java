package com.rbac2.unified.service.port.audit.result;

import java.time.Instant;
import java.util.List;

/**
 * 操作日志的用例结果。
 *
 * @param id 日志 ID
 * @param occurredAt 操作时间
 * @param actorName 操作人姓名
 * @param action 操作类型
 * @param targetNames 操作对象名称
 * @param detail 操作内容
 * @param result 操作结果
 */
public record OperationLogResult(
    long id,
    Instant occurredAt,
    String actorName,
    String action,
    List<String> targetNames,
    String detail,
    String result) {}
