package com.rbac2.unified.service.fullpower.application.audit;

import com.rbac2.unified.service.fullpower.domain.collaboration.AuditLogDependencies;
import com.rbac2.unified.service.fullpower.domain.model.AuditLog;
import com.rbac2.unified.service.fullpower.domain.model.BusinessApplication;
import com.rbac2.unified.service.fullpower.domain.model.RoleHierarchy;
import com.rbac2.unified.service.fullpower.domain.model.User;
import com.rbac2.unified.service.fullpower.domain.repository.AuditLogRepository;
import com.rbac2.unified.service.fullpower.domain.repository.BusinessApplicationRepository;
import com.rbac2.unified.service.fullpower.domain.repository.RoleRepository;
import com.rbac2.unified.service.fullpower.domain.repository.UserRepository;
import com.rbac2.unified.service.port.audit.command.WriteAuditLogCommand;
import com.rbac2.unified.service.port.audit.query.ListAuditLogsQuery;
import com.rbac2.unified.service.port.audit.result.AuditLogResult;
import com.rbac2.unified.service.port.common.CurrentIdentity;
import com.rbac2.unified.service.port.common.CurrentIdentityGateway;
import com.rbac2.unified.service.port.common.PageResult;
import com.rbac2.unified.service.port.error.BusinessException;
import java.time.Instant;
import java.util.List;
import java.util.Set;
import java.util.stream.Collectors;
import lombok.RequiredArgsConstructor;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Service;

/** 按可信会话装配操作日志，查询和映射当前应用的历史记录。 */
@Service
@RequiredArgsConstructor
@ConditionalOnProperty(name = "app.backend-strategy", havingValue = "fullpower")
public class AuditLogCatalogService {
  private final AuditLogDependencies dependencies;
  private final CurrentIdentityGateway identity;
  private final BusinessApplicationRepository applications;
  private final UserRepository users;
  private final RoleRepository roles;

  /** 加载当前应用、用户和角色图，交由日志聚合生成快照并保存。 */
  public AuditLogResult writeAuditLog(WriteAuditLogCommand command) {
    CurrentIdentity current = identity.currentIdentity();
    BusinessApplication app = currentApplication(current);
    User user = users.findById(current.userId())
        .orElseThrow(() -> BusinessException.unauthenticated("用户不存在"));
    RoleHierarchy hierarchy = new RoleHierarchy(roles.findAll());
    AuditLog.Operation operation = new AuditLog.Operation(
        command.type(), command.objectType(), command.objectId(), command.target(),
        command.before(), command.after(), command.result(), command.context());
    AuditLog entry = AuditLog.create(app, user, hierarchy, command.requestId(), Instant.now(), operation);
    AuditLog saved = entry.attach(dependencies).save();

    // 当前用户已加载，只有重试返回其他操作人的日志时才需要另查账号。
    Long actorId = saved.getActor().userId();
    Set<Long> existingUserIds = actorId.equals(current.userId())
        ? Set.of(actorId)
        : users.findExistingIds(Set.of(actorId));
    return toResult(saved, existingUserIds);
  }

  /** 按应用 ID 查询外部日志，批量读取本页仍存在的操作人 ID。 */
  public PageResult<AuditLogResult> listAuditLogs(ListAuditLogsQuery query) {
    BusinessApplication app = currentApplication(identity.currentIdentity());
    AuditLogRepository.Filter filter = new AuditLogRepository.Filter(
        query.actor(), query.actorId(), query.target(), query.from(), query.to());
    AuditLogRepository.LogPage page = dependencies.logs().findByApplicationId(
        app.getId(), filter, query.page(), query.pageSize());
    Set<Long> actorIds = page.items().stream()
        .map(log -> log.getActor().userId())
        .collect(Collectors.toSet());
    Set<Long> existingUserIds = users.findExistingIds(actorIds);
    List<AuditLogResult> items = page.items().stream()
        .map(log -> toResult(log, existingUserIds))
        .toList();
    return new PageResult<>(query.page(), query.pageSize(), page.total(), items);
  }

  /** 根据会话中的应用编码定位已登记的应用。 */
  private BusinessApplication currentApplication(CurrentIdentity current) {
    return applications.findByCode(current.applicationCode())
        .orElseThrow(() -> BusinessException.unauthenticated("应用不存在"));
  }

  /** 操作人资料沿用历史快照，账号删除状态由快照按当前用户 ID 集合判断。 */
  private AuditLogResult toResult(AuditLog log, Set<Long> existingUserIds) {
    AuditLog.ActorSnapshot snapshot = log.getActor();
    AuditLogResult.Actor actor = new AuditLogResult.Actor(
        snapshot.userId(), snapshot.username(), snapshot.name(), snapshot.roles(),
        snapshot.isDeleted(existingUserIds));
    AuditLog.Operation operation = log.getOperation();
    return new AuditLogResult(
        log.getId(), log.getApplicationCode(), log.getRequestId(), actor, log.getOccurredAt(),
        operation.type(), operation.objectType(), operation.objectId(), operation.target(),
        operation.before(), operation.after(), operation.result(), operation.context());
  }
}
