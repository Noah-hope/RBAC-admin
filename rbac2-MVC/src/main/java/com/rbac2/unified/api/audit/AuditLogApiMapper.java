package com.rbac2.unified.api.audit;

import com.rbac2.unified.api.audit.dto.WriteAuditLogDTO;
import com.rbac2.unified.api.audit.vo.AuditLogVO;
import com.rbac2.unified.service.port.audit.AuditOutcome;
import com.rbac2.unified.service.port.audit.command.WriteAuditLogCommand;
import com.rbac2.unified.service.port.audit.query.ListAuditLogsQuery;
import com.rbac2.unified.service.port.audit.result.AuditLogResult;
import java.time.OffsetDateTime;
import java.util.Map;
import java.util.regex.Pattern;
import lombok.AccessLevel;
import lombok.NoArgsConstructor;

/** 操作日志的请求与响应映射。 */
@NoArgsConstructor(access = AccessLevel.PRIVATE)
public final class AuditLogApiMapper {
  private static final Pattern TERM_ID = Pattern.compile("cpm-term-[0-9]+");
  private static final Pattern COURSE_ID = Pattern.compile("cpm-course-[0-9]+");
  private static final Pattern CLASS_ID = Pattern.compile("cpm-class-[0-9]+");

  /** 接入应用未提供操作结果时按成功记录。 */
  public static WriteAuditLogCommand toCommand(WriteAuditLogDTO input) {
    AuditOutcome result = input.result() == null ? AuditOutcome.SUCCESS : input.result();
    return new WriteAuditLogCommand(
        input.requestId(), input.type(), input.objectType(), input.objectId(), input.target(),
        input.before(), input.after(), result, input.context());
  }

  /** 将带时区偏移的查询边界转换为同一时间轴上的时刻。 */
  public static ListAuditLogsQuery toListAuditLogsQuery(
      String actor, Long actorId, String target, OffsetDateTime from, OffsetDateTime to, long page, int pageSize) {
    return new ListAuditLogsQuery(actor, actorId, target,
        from == null ? null : from.toInstant(), to == null ? null : to.toInstant(), page, pageSize);
  }

  /** 映射操作人快照和业务数据，按课程系统的约定补充范围标识。 */
  public static AuditLogVO toVO(AuditLogResult result) {
    AuditLogResult.Actor actor = result.actor();
    AuditLogVO.ActorVO actorVO = new AuditLogVO.ActorVO(
        actor.id(), actor.username(), actor.name(), actor.roles(), actor.deleted());
    Map<String, Object> context = result.context();
    return new AuditLogVO(
        result.id(), result.applicationCode(), result.requestId(), actorVO, result.at(),
        result.type(), result.objectType(), result.objectId(), result.target(),
        result.before(), result.after(), result.result(), context,
        scopeId(result, "term", TERM_ID),
        scopeId(result, "course", COURSE_ID),
        scopeId(result, "class", CLASS_ID));
  }

  /** 课程系统可能只传操作对象，如名单变更直接以教学班为对象。 */
  private static String scopeId(AuditLogResult result, String type, Pattern format) {
    Map<String, Object> context = result.context();
    if (context != null && context.get(type + "Id") instanceof String id && format.matcher(id).matches()) {
      return id;
    }
    return type.equals(result.objectType()) && format.matcher(result.objectId()).matches() ? result.objectId() : null;
  }
}
