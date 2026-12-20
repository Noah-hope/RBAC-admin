package com.rbac2.unified.infrastructure.logging;

import com.rbac2.unified.infrastructure.logging.OperationLogDocument.ActorSnapshot;
import com.rbac2.unified.infrastructure.logging.OperationLogDocument.Source;
import com.rbac2.unified.infrastructure.security.ProtectedData;
import com.rbac2.unified.service.port.audit.query.ListAuditLogsQuery;
import com.rbac2.unified.service.port.common.PageResult;
import com.rbac2.unified.service.port.error.BusinessException;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import java.util.function.Supplier;
import java.util.regex.Pattern;
import java.util.stream.Stream;
import lombok.RequiredArgsConstructor;
import org.bson.Document;
import org.springframework.dao.DataAccessResourceFailureException;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.dao.TransientDataAccessException;
import org.springframework.data.domain.Sort;
import org.springframework.data.mongodb.core.FindAndModifyOptions;
import org.springframework.data.mongodb.core.MongoTemplate;
import org.springframework.data.mongodb.core.index.IndexOperations;
import org.springframework.data.mongodb.core.index.IndexResolver;
import org.springframework.data.mongodb.core.query.Criteria;
import org.springframework.data.mongodb.core.query.Query;
import org.springframework.data.mongodb.core.query.Update;
import org.springframework.data.util.Lazy;
import org.springframework.stereotype.Repository;

/** 内部和外部操作日志共用的 MongoDB 存储。对外读取始终限定应用和日志来源。 */
@Repository
@RequiredArgsConstructor
public class MongoOperationLogStore {
  private static final Sort NEWEST_FIRST = Sort.by(Sort.Direction.DESC, "occurred_at", "_id");
  private final MongoTemplate mongo;
  private final ProtectedData protection;
  private final Lazy<IndexOperations> indexes = Lazy.of(this::createIndexes);

  /** 为新日志分配编号。内部操作逐条追加，外部操作按应用和请求编号去重。 */
  public OperationLogDocument insert(OperationLogDocument log) {
    if (log.source() == Source.INTERNAL) {
      return mongo.insert(numbered(log));
    }
    return externalAccess(() -> insertExternal(log));
  }

  /** 由部分唯一索引判定重复提交，只有查到相同请求时才返回原记录。 */
  private OperationLogDocument insertExternal(OperationLogDocument log) {
    indexes.get();
    OperationLogDocument entry = numbered(log);
    try {
      return mongo.insert(entry);
    } catch (DuplicateKeyException duplicate) {
      return findByRequestId(log.applicationId(), log.requestId()).orElseThrow(() -> duplicate);
    }
  }

  /** 首次写入外部日志前按文档注解创建索引，避免应用启动时连接 MongoDB。 */
  private IndexOperations createIndexes() {
    IndexOperations operations = mongo.indexOps(OperationLogDocument.class);
    IndexResolver resolver = IndexResolver.create(mongo.getConverter().getMappingContext());
    resolver.resolveIndexFor(OperationLogDocument.class).forEach(operations::createIndex);
    return operations;
  }

  /** 原子递增 counters 中的日志序号并取回新值。重复请求可以消耗编号。 */
  private long nextId() {
    String collection = mongo.getCollectionName(OperationLogDocument.class);
    Document counter = mongo.findAndModify(
        Query.query(Criteria.where("_id").is(collection)),
        new Update().inc("seq", 1L),
        FindAndModifyOptions.options().upsert(true).returnNew(true),
        Document.class, "counters");
    return counter.getLong("seq");
  }

  /** BSON Date 精确到毫秒，首次写入和重复查询返回相同的操作时间。 */
  private OperationLogDocument numbered(OperationLogDocument log) {
    return new OperationLogDocument(
        nextId(), log.source(), log.applicationId(), log.applicationCode(), log.requestId(), log.actor(),
        log.occurredAt().truncatedTo(ChronoUnit.MILLIS), log.type(), log.objectType(), log.objectId(),
        log.target(), log.before(), log.after(), log.result(), log.context());
  }

  /** 按接入应用和请求编号定位已保存的外部日志。 */
  public Optional<OperationLogDocument> findByRequestId(Long applicationId, String requestId) {
    Query query = Query.query(externalLogs(applicationId).and("request_id").is(requestId));
    return externalAccess(() -> Optional.ofNullable(mongo.findOne(query, OperationLogDocument.class)));
  }

  /** 无操作人关键字时直接在 MongoDB 分页，按账号或姓名筛选时先匹配再分页。 */
  public PageResult<OperationLogDocument> findExternal(Long applicationId, ListAuditLogsQuery filters) {
    Query query = buildQuery(applicationId, filters);
    return externalAccess(() -> filters.actor() == null
        ? databasePage(query, filters.page(), filters.pageSize())
        : actorPage(query, filters.actor(), filters.page(), filters.pageSize()));
  }

  /** 应用编码可重用，查询始终使用会话对应的应用 ID。 */
  private Criteria externalLogs(Long applicationId) {
    return Criteria.where("application_id").is(applicationId).and("source").is(Source.EXTERNAL);
  }

  /** 组合精确编号、对象摘要和闭区间时间条件。摘要按普通文本匹配。 */
  private Query buildQuery(Long applicationId, ListAuditLogsQuery filters) {
    Query query = Query.query(externalLogs(applicationId));
    if (filters.actorId() != null) {
      query.addCriteria(Criteria.where("actor.userId").is(filters.actorId()));
    }
    if (filters.target() != null) {
      query.addCriteria(Criteria.where("target").regex(Pattern.quote(filters.target()), "i"));
    }
    if (filters.from() != null || filters.to() != null) {
      Criteria time = Criteria.where("occurred_at");
      if (filters.from() != null) {
        Instant start = filters.from().truncatedTo(ChronoUnit.MILLIS);
        // 起点落在两毫秒之间时，前一毫秒的记录不在范围内。
        if (start.equals(filters.from())) {
          time.gte(start);
        } else {
          time.gt(start);
        }
      }
      if (filters.to() != null) {
        time.lte(filters.to().truncatedTo(ChronoUnit.MILLIS));
      }
      query.addCriteria(time);
    }
    return query;
  }

  /** 先统计总数，再对有效页计算偏移量，避免超大页码乘法溢出。 */
  private PageResult<OperationLogDocument> databasePage(Query query, long page, int size) {
    long total = mongo.count(query, OperationLogDocument.class);
    if (total == 0 || page - 1 > (total - 1) / size) {
      return new PageResult<>(page, size, total, List.of());
    }
    query.with(NEWEST_FIRST).skip((page - 1) * size).limit(size);
    return new PageResult<>(page, size, total, mongo.find(query, OperationLogDocument.class));
  }

  /** 在应用范围内按时间顺序流式匹配操作人，只保留当前页，同时统计全部匹配记录。 */
  private PageResult<OperationLogDocument> actorPage(Query query, String actor, long page, int size) {
    String keyword = actor.toLowerCase(Locale.ROOT);
    List<OperationLogDocument> items = new ArrayList<>(size);
    long total = 0;
    try (Stream<OperationLogDocument> logs = mongo.stream(query.with(NEWEST_FIRST), OperationLogDocument.class)) {
      Iterator<OperationLogDocument> matches = logs.filter(log -> matchesActor(log.actor(), keyword)).iterator();
      while (matches.hasNext()) {
        OperationLogDocument log = matches.next();
        if (total / size == page - 1) {
          items.add(log);
        }
        total++;
      }
    }
    return new PageResult<>(page, size, total, items);
  }

  /** 使用操作时的账号和姓名快照，账号命中时无需解密姓名。 */
  private boolean matchesActor(ActorSnapshot actor, String keyword) {
    return actor.username().toLowerCase(Locale.ROOT).contains(keyword)
        || protection.decrypt(actor.nameCiphertext()).toLowerCase(Locale.ROOT).contains(keyword);
  }

  /** 外部日志服务不可用时返回约定的业务错误，内部写入异常交由 AOP 处理。 */
  private <T> T externalAccess(Supplier<T> action) {
    try {
      return action.get();
    } catch (DataAccessResourceFailureException | TransientDataAccessException error) {
      throw BusinessException.auditLogUnavailable();
    }
  }
}
