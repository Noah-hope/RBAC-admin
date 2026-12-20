package com.rbac2.unified.infrastructure.logging;

import com.rbac2.unified.service.port.audit.AuditOutcome;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import org.springframework.data.annotation.Id;
import org.springframework.data.mongodb.core.index.CompoundIndex;
import org.springframework.data.mongodb.core.index.CompoundIndexes;
import org.springframework.data.mongodb.core.mapping.Document;
import org.springframework.data.mongodb.core.mapping.Field;

/**
 * RBAC2 内部操作与接入应用共用的日志文档。
 * 外部日志按应用 ID 和请求编号去重，内部日志省略请求编号，身份未知时省略操作人。
 */
@Document(collection = "operation_logs")
@CompoundIndexes({
    @CompoundIndex(
        name = "uk_app_request",
        def = "{'application_id': 1, 'request_id': 1}",
        unique = true,
        partialFilter = "{'source': 'EXTERNAL'}"),
    @CompoundIndex(
        name = "idx_app_time",
        def = "{'application_id': 1, 'source': 1, 'occurred_at': -1, '_id': -1}"),
    @CompoundIndex(
        name = "idx_app_actor_time",
        def = "{'application_id': 1, 'source': 1, 'actor.id': 1, 'occurred_at': -1, '_id': -1}")
})
public record OperationLogDocument(
    @Id
    Long id,
    Source source,
    @Field("application_id")
    Long applicationId,
    @Field("application_code")
    String applicationCode,
    @Field("request_id")
    String requestId,
    ActorSnapshot actor,
    @Field("occurred_at")
    Instant occurredAt,
    String type,
    @Field("object_type")
    String objectType,
    @Field("object_id")
    String objectId,
    String target,
    Map<String, Object> before,
    Map<String, Object> after,
    AuditOutcome result,
    Map<String, Object> context) {

  /** 由写入入口区分内部 AOP 日志和接入应用提交的日志。 */
  public enum Source {
    INTERNAL,
    EXTERNAL
  }

  /** 保存操作时的身份快照。姓名存放 AES-GCM 密文，账号当前是否已删除在查询时判断。 */
  public record ActorSnapshot(
      @Field("id")
      Long userId,
      String username,
      @Field("name")
      byte[] nameCiphertext,
      List<String> roles) {

    /** 保留姓名密文和角色列表的副本。 */
    public ActorSnapshot {
      nameCiphertext = nameCiphertext.clone();
      roles = List.copyOf(roles);
    }

    /** 返回姓名密文副本。 */
    @Override
    public byte[] nameCiphertext() {
      return nameCiphertext.clone();
    }

    /** 避免输出操作人资料。 */
    @Override
    public String toString() {
      return "ActorSnapshot[已隐藏]";
    }
  }

  /** 避免输出操作人资料和业务快照。 */
  @Override
  public String toString() {
    return "OperationLogDocument[已隐藏]";
  }
}
