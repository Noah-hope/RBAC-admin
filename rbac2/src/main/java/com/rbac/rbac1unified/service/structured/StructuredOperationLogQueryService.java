package com.rbac.rbac1unified.service.structured;

import com.rbac.rbac1unified.config.MongoAuditStore;
import static com.rbac.rbac1unified.service.structured.StructuredDepartmentService.isTotalAdmin;

import com.rbac.rbac1unified.entity.OperationLog;
import com.rbac.rbac1unified.entity.OperationLogTarget;
import com.rbac.rbac1unified.mapper.OperationLogMapper;
import com.rbac.rbac1unified.mapper.OperationLogTargetMapper;
import com.rbac.rbac1unified.service.OperationLogQueryService;
import com.rbac.rbac1unified.service.SessionUser;
import com.rbac.rbac1unified.vo.OperationLogVO;
import com.rbac.rbac1unified.vo.PageVO;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;
import lombok.RequiredArgsConstructor;
import org.springframework.context.annotation.Profile;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * 操作记录查询：总管理员看全部记录，部门管理员只看涉及其管理部门用户的记录。
 */
@Service
@Profile("structured")
@RequiredArgsConstructor
public class StructuredOperationLogQueryService implements OperationLogQueryService {

  private final StructuredDepartmentService departments;

  private final OperationLogMapper logs;

  private final OperationLogTargetMapper targets;
  private final com.rbac.rbac1unified.config.DataProtection protection;
  private final org.springframework.beans.factory.ObjectProvider<MongoAuditStore> mongo;

  /**
   * 分页查询操作记录。
   *
   * <p>部门管理员只能看到范围为 USER_SCOPE 且对象在事件发生时属于其管理部门的记录，
   * 并且每条记录只显示这些可见对象的名称。
   *
   * @param actor 当前操作人
   * @param page 页码，从 1 开始
   * @param pageSize 每页条数
   * @param keyword 匹配操作人、动作、详情或对象名称，空串表示不过滤
   * @return 按发生时间倒序的一页记录
   */
  @Transactional(readOnly = true)
  @Override
  public PageVO<OperationLogVO> list(SessionUser actor, int page, int pageSize, String keyword) {
    boolean totalAdmin = isTotalAdmin(actor);
    List<Long> departmentIds =
        totalAdmin
            ? List.<Long>of()
            : departments.managedDepartments(actor, null).stream()
                .map(department -> department.getId())
                .toList();
    MongoAuditStore store = mongo.getIfAvailable();
    if (store != null) {
      List<OperationLogVO> records = store.read(totalAdmin, departmentIds).stream()
          .map(document -> mongoView(document, totalAdmin, departmentIds)).toList();
      return filter(records, page, pageSize, keyword);
    }

    Page<OperationLog> matches = totalAdmin
        ? logs.searchAll("", org.springframework.data.domain.Pageable.unpaged())
        : logs.searchByDepartmentScope(departmentIds, "", org.springframework.data.domain.Pageable.unpaged());
    List<Long> logIds = matches.stream().map(OperationLog::getId).toList();
    if (logIds.isEmpty()) {
      return new PageVO<>(List.of(), page, pageSize, 0);
    }

    List<OperationLogTarget> visibleTargets =
        totalAdmin
            ? targets.findByOperationLogIdInOrderByTargetNoAsc(logIds)
            : targets.findByOperationLogIdInAndDepartmentIdAtEventInOrderByTargetNoAsc(
                logIds, departmentIds);
    Map<Long, List<String>> namesByLog =
        visibleTargets.stream()
            .collect(
                Collectors.groupingBy(
                    target -> target.getOperationLogId(),
                    Collectors.mapping(target -> OperationLogTarget.USER.equals(target.getTargetType())
                        ? protection.readAuditName(target.getTargetName()) : target.getTargetName(), Collectors.toList())));
    List<OperationLogVO> items =
        matches.stream()
            .map(
                log ->
                    new OperationLogVO(
                        log.getId(),
                        log.getOccurredAt().toInstant(ZoneOffset.UTC),
                        protection.readAuditName(log.getActorName()),
                        log.getAction(),
                        namesByLog.getOrDefault(log.getId(), List.of()),
                        log.getDetail(),
                        log.getResult()))
            .toList();
    return filter(items, page, pageSize, keyword);
  }

  /** 只在可见范围内解密和匹配审计快照。 */
  private PageVO<OperationLogVO> filter(List<OperationLogVO> records, int page, int pageSize, String keyword) {
    List<OperationLogVO> matched = records.stream()
        .filter(record -> keyword.isEmpty() || record.actorName().contains(keyword)
            || record.action().contains(keyword) || record.detail().contains(keyword)
            || record.targetNames().stream().anyMatch(name -> name.contains(keyword)))
        .toList();
    return new PageVO<>(matched.stream().skip((long) (page - 1) * pageSize).limit(pageSize).toList(),
        page, pageSize, matched.size());
  }

  private OperationLogVO mongoView(org.bson.Document entry, boolean totalAdmin, List<Long> departmentIds) {
    List<String> names = entry.getList("targets", org.bson.Document.class).stream()
        .filter(target -> totalAdmin || departmentIds.contains(target.getLong("department_id_at_event")))
        .map(target -> OperationLogTarget.USER.equals(target.getString("type"))
            ? protection.readAuditName(target.getString("name")) : target.getString("name"))
        .toList();
    return new OperationLogVO(entry.getLong("_id"), entry.getDate("occurred_at").toInstant(),
        protection.readAuditName(entry.getString("actor_name_ciphertext")), entry.getString("action"),
        names, entry.getString("detail"), entry.getString("result"));
  }
}
