package com.rbac2.unified.service.ddd.domain.model;

import com.rbac2.unified.service.port.audit.AuditOutcome;
import java.time.Instant;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import lombok.AccessLevel;
import lombok.AllArgsConstructor;
import lombok.Getter;

/** 接入应用的操作日志。创建后保留操作发生时的身份和业务数据。 */
@Getter
@AllArgsConstructor(access = AccessLevel.PRIVATE)
public final class AuditLog {
  private final Long id;
  private final Long applicationId;
  private final String applicationCode;
  private final UUID requestId;
  private final ActorSnapshot actor;
  private final Instant occurredAt;
  private final Operation operation;

  /** 根据当前应用、用户及其有效角色创建日志，编号由仓储保存时分配。 */
  public static AuditLog create(
      BusinessApplication application,
      User user,
      RoleHierarchy hierarchy,
      UUID requestId,
      Instant occurredAt,
      Operation operation) {
    List<String> roles = hierarchy.assignments(user, false).stream()
        .map(assignment -> hierarchy.require(assignment.id()).getName())
        .distinct()
        .toList();
    ActorSnapshot actor = new ActorSnapshot(user.getId(), user.getUsername(), user.getName(), roles);
    return new AuditLog(null, application.getId(), application.getCode(), requestId, actor, occurredAt, operation);
  }

  /** 从持久化快照恢复日志，保留原编号、操作时间和操作人信息。 */
  public static AuditLog restore(
      Long id,
      Long applicationId,
      String applicationCode,
      UUID requestId,
      ActorSnapshot actor,
      Instant occurredAt,
      Operation operation) {
    return new AuditLog(id, applicationId, applicationCode, requestId, actor, occurredAt, operation);
  }

  /** 操作时的用户资料和角色名称。账号当前是否已删除由查询时判断。 */
  public record ActorSnapshot(Long userId, String username, String name, List<String> roles) {

    /** 保留独立的只读角色列表。 */
    public ActorSnapshot {
      roles = List.copyOf(roles);
    }

    /** 按原操作人的 ID 判断账号是否已删除，停用账号仍算存在。 */
    public boolean isDeleted(Set<Long> existingUserIds) {
      return !existingUserIds.contains(userId);
    }

    /** 避免输出操作人资料。 */
    @Override
    public String toString() {
      return "ActorSnapshot[已隐藏]";
    }
  }

  /** 接入应用记录的业务操作及其影响。 */
  public record Operation(
      String type,
      String objectType,
      String objectId,
      String target,
      Map<String, Object> before,
      Map<String, Object> after,
      AuditOutcome result,
      Map<String, Object> context) {

    /** 固定修改前后的数据和扩展信息，保留缺省字段与显式空值的区别。 */
    public Operation {
      before = snapshot(before);
      after = snapshot(after);
      context = snapshot(context);
    }

    /** 复制 JSON 对象并保留允许为 null 的字段，如尚未填写的分数。 */
    private static <K> Map<K, Object> snapshot(Map<K, ?> fields) {
      if (fields == null) {
        return null;
      }
      Map<K, Object> copy = new LinkedHashMap<>();
      fields.forEach((key, value) -> copy.put(key, snapshotValue(value)));
      return Collections.unmodifiableMap(copy);
    }

    /** 嵌套对象和数组也要独立保存，防止后续业务修改影响历史记录。 */
    private static Object snapshotValue(Object value) {
      return switch (value) {
        case Map<?, ?> fields -> snapshot(fields);
        case List<?> items -> items.stream().map(Operation::snapshotValue).toList();
        case null, default -> value;
      };
    }

    /** 避免输出操作对象和业务数据。 */
    @Override
    public String toString() {
      return "Operation[已隐藏]";
    }
  }
}
