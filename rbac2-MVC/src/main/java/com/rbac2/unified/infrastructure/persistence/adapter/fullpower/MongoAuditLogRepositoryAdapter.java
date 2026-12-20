package com.rbac2.unified.infrastructure.persistence.adapter.fullpower;

import com.rbac2.unified.infrastructure.logging.MongoOperationLogStore;
import com.rbac2.unified.infrastructure.logging.OperationLogDocument;
import com.rbac2.unified.infrastructure.security.ProtectedData;
import com.rbac2.unified.service.fullpower.domain.model.AuditLog;
import com.rbac2.unified.service.fullpower.domain.repository.AuditLogRepository;
import com.rbac2.unified.service.port.audit.query.ListAuditLogsQuery;
import com.rbac2.unified.service.port.common.PageResult;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Repository;

/** 在 FullPower 操作日志聚合和 MongoDB 共享日志文档之间转换。 */
@Repository("fullpowerAuditLogRepository")
@RequiredArgsConstructor
public class MongoAuditLogRepositoryAdapter implements AuditLogRepository {
  private final MongoOperationLogStore store;
  private final ProtectedData protection;

  /** 从实际保存的文档恢复日志，重复提交时保留首次写入的编号、时间和快照。 */
  @Override
  public AuditLog save(AuditLog value) {
    return restore(store.insert(toDocument(value)));
  }

  /** 仅查询指定应用的外部日志，保留筛选后的总数和当前页顺序。 */
  @Override
  public LogPage findByApplicationId(Long applicationId, Filter filter, long page, int pageSize) {
    ListAuditLogsQuery query = new ListAuditLogsQuery(
        filter.actor(), filter.actorId(), filter.target(), filter.from(), filter.to(), page, pageSize);
    PageResult<OperationLogDocument> result = store.findExternal(applicationId, query);
    return new LogPage(result.total(), result.items().stream().map(this::restore).toList());
  }

  /** 加密操作人姓名，固定使用外部日志来源。 */
  private OperationLogDocument toDocument(AuditLog value) {
    AuditLog.ActorSnapshot actor = value.getActor();
    OperationLogDocument.ActorSnapshot snapshot = new OperationLogDocument.ActorSnapshot(
        actor.userId(), actor.username(), protection.encrypt(actor.name()), actor.roles());
    AuditLog.Operation operation = value.getOperation();
    return new OperationLogDocument(
        value.getId(), OperationLogDocument.Source.EXTERNAL, value.getApplicationId(),
        value.getApplicationCode(), value.getRequestId().toString(), snapshot, value.getOccurredAt(),
        operation.type(), operation.objectType(), operation.objectId(), operation.target(),
        operation.before(), operation.after(), operation.result(), operation.context());
  }

  /** 解密历史姓名，按文档中的原始身份和业务快照恢复聚合。 */
  private AuditLog restore(OperationLogDocument document) {
    OperationLogDocument.ActorSnapshot snapshot = document.actor();
    AuditLog.ActorSnapshot actor = new AuditLog.ActorSnapshot(
        snapshot.userId(), snapshot.username(), protection.decrypt(snapshot.nameCiphertext()), snapshot.roles());
    AuditLog.Operation operation = new AuditLog.Operation(
        document.type(), document.objectType(), document.objectId(), document.target(),
        document.before(), document.after(), document.result(), document.context());
    return AuditLog.restore(
        document.id(), document.applicationId(), document.applicationCode(),
        UUID.fromString(document.requestId()), actor, document.occurredAt(), operation);
  }
}
