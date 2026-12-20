package com.rbac2.unified.service.structured.audit;

import com.rbac2.unified.infrastructure.logging.MongoOperationLogStore;
import com.rbac2.unified.infrastructure.logging.OperationLogDocument;
import com.rbac2.unified.infrastructure.logging.OperationLogDocument.ActorSnapshot;
import com.rbac2.unified.infrastructure.logging.OperationLogDocument.Source;
import com.rbac2.unified.infrastructure.persistence.entity.ApplicationEntity;
import com.rbac2.unified.infrastructure.persistence.entity.UserEntity;
import com.rbac2.unified.infrastructure.persistence.repository.ApplicationJpaRepository;
import com.rbac2.unified.infrastructure.persistence.repository.UserJpaRepository;
import com.rbac2.unified.infrastructure.security.ProtectedData;
import com.rbac2.unified.service.port.audit.AuditLogUseCase;
import com.rbac2.unified.service.port.audit.command.WriteAuditLogCommand;
import com.rbac2.unified.service.port.audit.query.ListAuditLogsQuery;
import com.rbac2.unified.service.port.audit.result.AuditLogResult;
import com.rbac2.unified.service.port.common.CurrentIdentity;
import com.rbac2.unified.service.port.common.CurrentIdentityGateway;
import com.rbac2.unified.service.port.common.PageResult;
import com.rbac2.unified.service.port.error.BusinessException;
import com.rbac2.unified.service.port.user.result.UserAuthorizationResult.AssignedRole;
import com.rbac2.unified.service.structured.role.StructuredGrants;
import java.time.Instant;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;
import lombok.RequiredArgsConstructor;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** 接入应用的操作日志。MySQL 只读取身份和授权资料，日志由 MongoDB 保存。 */
@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
@ConditionalOnProperty(name = "app.backend-strategy", havingValue = "structured", matchIfMissing = true)
public class StructuredAuditLogService implements AuditLogUseCase {
  private final CurrentIdentityGateway identity;
  private final ApplicationJpaRepository applications;
  private final UserJpaRepository users;
  private final StructuredGrants grants;
  private final ProtectedData protection;
  private final MongoOperationLogStore store;

  /** 由当前会话确定应用和操作人，服务端记录操作时间。 */
  @Override
  public AuditLogResult writeAuditLog(WriteAuditLogCommand command) {
    CurrentIdentity current = identity.currentIdentity();
    ApplicationEntity app = currentApplication(current);
    ActorSnapshot actor = actorSnapshot(current.userId(), app.getId());
    OperationLogDocument entry = new OperationLogDocument(
        null, Source.EXTERNAL, app.getId(), app.getCode(), command.requestId().toString(), actor,
        Instant.now(), command.type(), command.objectType(), command.objectId(), command.target(),
        command.before(), command.after(), command.result(), command.context());
    OperationLogDocument saved = store.insert(entry);

    // 同一应用重试时，原日志的操作人可能与当前用户不同。
    Long actorId = saved.actor().userId();
    boolean deleted = !actorId.equals(current.userId()) && !users.existsById(actorId);
    return toResult(saved, deleted);
  }

  /** 按应用 ID 查询外部日志，保留存储层筛选后的总数和顺序。 */
  @Override
  public PageResult<AuditLogResult> listAuditLogs(ListAuditLogsQuery query) {
    ApplicationEntity app = currentApplication(identity.currentIdentity());
    PageResult<OperationLogDocument> page = store.findExternal(app.getId(), query);
    Set<Long> existing = existingActorIds(page.items());
    List<AuditLogResult> items = page.items().stream()
        .map(log -> toResult(log, !existing.contains(log.actor().userId())))
        .toList();
    return new PageResult<>(page.page(), page.pageSize(), page.total(), items);
  }

  /** 用会话中的应用编码定位已登记的应用。 */
  private ApplicationEntity currentApplication(CurrentIdentity current) {
    return applications.findByCode(current.applicationCode())
        .orElseThrow(() -> BusinessException.unauthenticated("应用不存在"));
  }

  /** 校验用户资料后复制姓名密文，快照包含直接和继承获得的有效角色。 */
  private ActorSnapshot actorSnapshot(Long userId, Long applicationId) {
    UserEntity user = users.findById(userId)
        .orElseThrow(() -> BusinessException.unauthenticated("用户不存在"));
    protection.verify(user.getProfileMac(), protection.profile(user));
    List<String> roles = grants.current(user, applicationId).roles().stream()
        .map(AssignedRole::roleName)
        .distinct()
        .toList();
    return new ActorSnapshot(user.getId(), user.getUsername(), user.getNameCiphertext(), roles);
  }

  /** 一次查询本页仍存在的用户，停用账号也算存在。 */
  private Set<Long> existingActorIds(List<OperationLogDocument> items) {
    if (items.isEmpty()) {
      return Set.of();
    }
    Set<Long> ids = items.stream().map(log -> log.actor().userId()).collect(Collectors.toSet());
    return users.findAllById(ids).stream().map(UserEntity::getId).collect(Collectors.toSet());
  }

  /** 从历史快照还原账号、姓名和角色，仅删除状态取当前值。 */
  private AuditLogResult toResult(OperationLogDocument log, boolean deleted) {
    ActorSnapshot snapshot = log.actor();
    AuditLogResult.Actor actor = new AuditLogResult.Actor(
        snapshot.userId(), snapshot.username(), protection.decrypt(snapshot.nameCiphertext()),
        snapshot.roles(), deleted);
    return new AuditLogResult(
        log.id(), log.applicationCode(), UUID.fromString(log.requestId()), actor, log.occurredAt(),
        log.type(), log.objectType(), log.objectId(), log.target(), log.before(), log.after(),
        log.result(), log.context());
  }
}
