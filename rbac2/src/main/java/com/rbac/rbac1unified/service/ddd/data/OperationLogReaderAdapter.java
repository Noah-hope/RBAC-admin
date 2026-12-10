package com.rbac.rbac1unified.service.ddd.data;

import com.rbac.rbac1unified.config.DataProtection;
import com.rbac.rbac1unified.config.MongoAuditStore;
import com.rbac.rbac1unified.entity.OperationLog;
import com.rbac.rbac1unified.entity.OperationLogTarget;
import com.rbac.rbac1unified.mapper.OperationLogMapper;
import com.rbac.rbac1unified.mapper.OperationLogTargetMapper;
import com.rbac.rbac1unified.service.ddd.application.audit.OperationLogReader;
import com.rbac.rbac1unified.service.ddd.application.audit.OperationLogResult;
import com.rbac.rbac1unified.service.ddd.application.shared.PageResult;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;
import lombok.RequiredArgsConstructor;
import org.bson.Document;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.context.annotation.Profile;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Component;

/** 查询 MongoDB 审计读模型，在可见范围内解密后按名称筛选。 */
@Component
@Profile("ddd")
@RequiredArgsConstructor
public class OperationLogReaderAdapter implements OperationLogReader {
  private final OperationLogMapper logs;
  private final OperationLogTargetMapper targets;
  private final DataProtection protection;
  private final ObjectProvider<MongoAuditStore> mongo;

  @Override
  public PageResult<OperationLogResult> searchAll(String keyword, int page, int pageSize) {
    return search(true, List.of(), keyword, page, pageSize);
  }

  @Override
  public PageResult<OperationLogResult> searchInDepartments(Set<Long> departmentIds, String keyword,
      int page, int pageSize) {
    return search(false, List.copyOf(departmentIds), keyword, page, pageSize);
  }

  private PageResult<OperationLogResult> search(boolean global, List<Long> scope, String keyword, int page, int size) {
    MongoAuditStore store = mongo.getIfAvailable();
    List<OperationLogResult> entries = store == null ? sql(global, scope)
        : store.read(global, scope).stream().map(doc -> view(doc, global, scope)).toList();
    List<OperationLogResult> matched = entries.stream().filter(row -> keyword.isEmpty()
        || row.actorName().contains(keyword) || row.action().contains(keyword) || row.detail().contains(keyword)
        || row.targetNames().stream().anyMatch(name -> name.contains(keyword))).toList();
    return new PageResult<>(matched.stream().skip((long) (page - 1) * size).limit(size).toList(),
        page, size, matched.size());
  }

  /** 在未启用 MongoDB 的测试环境读取同一批审计快照。 */
  private List<OperationLogResult> sql(boolean global, List<Long> scope) {
    List<OperationLog> rows = global ? logs.searchAll("", Pageable.unpaged()).getContent()
        : logs.searchByDepartmentScope(scope, "", Pageable.unpaged()).getContent();
    List<Long> ids = rows.stream().map(OperationLog::getId).toList();
    if (ids.isEmpty()) {
      return List.of();
    }
    List<OperationLogTarget> visible = global ? targets.findByOperationLogIdInOrderByTargetNoAsc(ids)
        : targets.findByOperationLogIdInAndDepartmentIdAtEventInOrderByTargetNoAsc(ids, scope);
    Map<Long, List<String>> names = visible.stream().collect(Collectors.groupingBy(
        OperationLogTarget::getOperationLogId,
        Collectors.mapping(target -> targetName(target.getTargetType(), target.getTargetName()), Collectors.toList())));
    return rows.stream().map(row -> new OperationLogResult(row.getId(), row.getOccurredAt().toInstant(ZoneOffset.UTC),
        protection.readAuditName(row.getActorName()), row.getAction(),
        names.getOrDefault(row.getId(), List.of()), row.getDetail(), row.getResult())).toList();
  }

  private OperationLogResult view(Document doc, boolean global, List<Long> scope) {
    List<String> names = doc.getList("targets", Document.class).stream()
        .filter(target -> global || scope.contains(target.getLong("department_id_at_event")))
        .map(target -> targetName(target.getString("type"), target.getString("name"))).toList();
    return new OperationLogResult(doc.getLong("_id"), doc.getDate("occurred_at").toInstant(),
        protection.readAuditName(doc.getString("actor_name_ciphertext")), doc.getString("action"),
        names, doc.getString("detail"), doc.getString("result"));
  }

  private String targetName(String type, String name) {
    return OperationLogTarget.USER.equals(type) ? protection.readAuditName(name) : name;
  }
}
