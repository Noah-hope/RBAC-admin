package com.rbac2.unified.service.fullpower.domain.model;

import com.rbac2.unified.service.fullpower.domain.collaboration.AuditLogDependencies;
import com.rbac2.unified.service.port.audit.AuditOutcome;
import java.time.Instant;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.RequiredArgsConstructor;

/** 接入应用的操作日志聚合根。操作发生时的身份和业务数据在创建后保持不变。 */
@Getter
@RequiredArgsConstructor(access = AccessLevel.PRIVATE)
public final class AuditLog {
  private final Long id;
  private final Long applicationId;
  private final String applicationCode;
  private final UUID requestId;
  private final ActorSnapshot actor;
  private final Instant occurredAt;
  private final Operation operation;

  @Getter(AccessLevel.NONE)
  private transient AuditLogDependencies dependencies;

  /** 由目录装配本次操作使用的日志仓储。 */
  public AuditLog attach(AuditLogDependencies dependencies) {
    this.dependencies = dependencies;
    return this;
  }

  /** 按可信会话对应的应用、用户和有效角色创建日志，编号由仓储分配。 */
  public static AuditLog create(
      BusinessApplication application,
      User user,
      RoleHierarchy hierarchy,
      UUID requestId,
      Instant occurredAt,
      Operation operation) {
    return new AuditLog(null, application.getId(), application.getCode(), requestId,
        ActorSnapshot.capture(user, hierarchy), occurredAt, operation);
  }

  /** 从持久化快照恢复，不按当前用户资料重新计算历史角色。 */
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

  /** 追加日志，同一应用重复提交相同请求编号时以仓储返回的首次记录为准。 */
  public AuditLog save() {
    return dependencies.logs().save(this).attach(dependencies);
  }

  /** 操作发生时的账号、姓名和角色。 */
  public record ActorSnapshot(Long userId, String username, String name, List<String> roles) {

    /** 固定角色列表，避免后续角色调整影响历史日志。 */
    public ActorSnapshot {
      roles = List.copyOf(roles);
    }

    /** 记录当前生效的直接角色和继承角色，角色名称只保留一次。 */
    private static ActorSnapshot capture(User user, RoleHierarchy hierarchy) {
      List<String> roles = hierarchy.assignments(user, false).stream()
          .map(assignment -> hierarchy.require(assignment.id()).getName())
          .distinct()
          .toList();
      return new ActorSnapshot(user.getId(), user.getUsername(), user.getName(), roles);
    }

    /** 按原操作人的 ID 判断账号当前是否已删除，停用账号仍算存在。 */
    public boolean isDeleted(Set<Long> existingUserIds) {
      return !existingUserIds.contains(userId);
    }

    /** 避免输出操作人资料。 */
    @Override
    public String toString() {
      return "ActorSnapshot[已隐藏]";
    }
  }

  /** 接入应用提交的业务操作、数据变化和扩展信息。 */
  public record Operation(
      String type,
      String objectType,
      String objectId,
      String target,
      Map<String, Object> before,
      Map<String, Object> after,
      AuditOutcome result,
      Map<String, Object> context) {

    /** 冻结业务快照，保留缺省字段和显式空值的区别。 */
    public Operation {
      before = snapshot(before);
      after = snapshot(after);
      context = snapshot(context);
    }

    /** 复制 JSON 对象，允许尚未填写的分数等字段取 null。 */
    private static <K> Map<K, Object> snapshot(Map<K, ?> fields) {
      if (fields == null) {
        return null;
      }
      Map<K, Object> copy = new LinkedHashMap<>();
      fields.forEach((key, value) -> copy.put(key, snapshotValue(value)));
      return Collections.unmodifiableMap(copy);
    }

    /** 递归复制嵌套对象和数组，避免保留调用方可修改的集合。 */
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
