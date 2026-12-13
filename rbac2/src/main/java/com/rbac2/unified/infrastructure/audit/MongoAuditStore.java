package com.rbac2.unified.infrastructure.audit;

import com.mongodb.ConnectionString;
import com.mongodb.MongoClientSettings;
import com.mongodb.client.MongoClient;
import com.mongodb.client.MongoClients;
import com.rbac2.unified.infrastructure.persistence.entity.OperationLog;
import com.rbac2.unified.infrastructure.persistence.entity.OperationLogTarget;
import com.rbac2.unified.infrastructure.persistence.mapper.OperationLogMapper;
import com.rbac2.unified.infrastructure.persistence.mapper.OperationLogTargetMapper;
import com.rbac2.unified.infrastructure.security.DataProtection;
import jakarta.annotation.PreDestroy;
import java.time.ZoneOffset;
import java.util.Date;
import java.util.List;
import java.util.concurrent.TimeUnit;
import org.bson.Document;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.dao.DataAccessException;
import org.springframework.dao.DataAccessResourceFailureException;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.data.mongodb.core.MongoTemplate;
import org.springframework.data.mongodb.core.query.Criteria;
import org.springframework.data.mongodb.core.query.Query;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.event.TransactionalEventListener;

/** 将已提交的操作记录投递到 MongoDB，按 SQL 日志 ID 幂等写入。 */
@Service
@ConditionalOnProperty(name = "rbac.audit.mongo.enabled", havingValue = "true", matchIfMissing = true)
public class MongoAuditStore {
  private static final String COLLECTION = "operation_logs";

  private final MongoClient client;
  private final MongoTemplate mongo;
  private final OperationLogMapper logs;
  private final OperationLogTargetMapper targets;
  private final DataProtection protection;

  /** MongoDB 地址由部署配置提供。 */
  public MongoAuditStore(OperationLogMapper logs, OperationLogTargetMapper targets,
      DataProtection protection,
      @Value("${RBAC2_MONGO_URI:mongodb://localhost:27017/rbac2}") String uri) {
    this.logs = logs;
    this.targets = targets;
    this.protection = protection;
    ConnectionString connection = new ConnectionString(uri);
    client = MongoClients.create(MongoClientSettings.builder().applyConnectionString(connection)
        .applyToClusterSettings(settings -> settings.serverSelectionTimeout(3, TimeUnit.SECONDS)).build());
    String database = connection.getDatabase() == null ? "rbac2" : connection.getDatabase();
    mongo = new MongoTemplate(client, database);
  }

  /** 只投递已提交记录，失败时由后续审计读取继续处理持久化队列。 */
  @TransactionalEventListener
  @Transactional(propagation = Propagation.REQUIRES_NEW)
  public void afterCommit(AuditCommitted event) {
    OperationLog log = logs.findById(event.id()).orElseThrow();
    try {
      export(log);
    } catch (DataAccessException unavailable) {
      // MySQL 已提交，保留待投递记录，避免客户端重试已成功的业务操作。
    }
  }

  /** 补齐待投递记录，再从 MongoDB 按管理范围读取。 */
  @Transactional(propagation = Propagation.REQUIRES_NEW)
  public List<Document> read(boolean totalAdmin, List<Long> departmentIds) {
    try {
      List<OperationLog> pending = logs.findByMongoExportedFalseOrderByIdAsc(PageRequest.of(0, 100));
      while (!pending.isEmpty()) {
        pending.forEach(this::export);
        pending = logs.findByMongoExportedFalseOrderByIdAsc(PageRequest.of(0, 100));
      }
      Query visible = new Query();
      if (!totalAdmin) {
        visible.addCriteria(Criteria.where("scope").is(OperationLog.USER_SCOPE)
            .and("targets.department_id_at_event").in(departmentIds));
      }
      return mongo.find(visible.with(Sort.by(Sort.Direction.DESC, "occurred_at", "_id")),
          Document.class, COLLECTION);
    } catch (DataAccessException error) {
      throw new DataAccessResourceFailureException("MongoDB 操作记录暂不可用。", error);
    }
  }

  private void export(OperationLog log) {
    List<Document> snapshots = targets.findByOperationLogIdInOrderByTargetNoAsc(List.of(log.getId()))
        .stream().map(this::targetDocument).toList();
    Document document = new Document("_id", log.getId())
        .append("occurred_at", Date.from(log.getOccurredAt().toInstant(ZoneOffset.UTC)))
        .append("actor_user_id", log.getActorUserId())
        .append("actor_name_ciphertext", protection.auditName(protection.readAuditName(log.getActorName())))
        .append("action", log.getAction()).append("scope", log.getScope())
        .append("detail", log.getDetail()).append("result", log.getResult())
        .append("targets", snapshots);
    mongo.save(document, COLLECTION);
    log.setMongoExported(true);
  }

  private Document targetDocument(OperationLogTarget target) {
    return new Document("type", target.getTargetType()).append("id", target.getTargetId())
        .append("name", OperationLogTarget.USER.equals(target.getTargetType())
            ? protection.auditName(protection.readAuditName(target.getTargetName())) : target.getTargetName())
        .append("department_id_at_event", target.getDepartmentIdAtEvent());
  }

  /** 关闭 MongoDB 客户端连接池。 */
  @PreDestroy
  public void close() {
    client.close();
  }
}
