package com.rbac2.unified.infrastructure.logging;

import com.rbac2.unified.infrastructure.logging.OperationLogDocument.ActorSnapshot;
import com.rbac2.unified.infrastructure.logging.OperationLogDocument.Source;
import com.rbac2.unified.infrastructure.persistence.repository.ApplicationJpaRepository;
import com.rbac2.unified.infrastructure.security.ProtectedData;
import com.rbac2.unified.service.port.audit.AuditOutcome;
import com.rbac2.unified.service.port.auth.PermissionCheckUseCase;
import com.rbac2.unified.service.port.auth.result.IdentityCurrentUserResult;
import java.time.Instant;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.aspectj.lang.ProceedingJoinPoint;
import org.aspectj.lang.annotation.Around;
import org.aspectj.lang.annotation.Aspect;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;

/** 自动记录 RBAC2 内部写操作，不采集用例参数、返回值或异常详情。 */
@Slf4j
@Aspect
@Component
@Order(0)
@RequiredArgsConstructor
public class OperationLogAspect {
  private static final String PERMISSION_CENTER = "permission-center";
  private final MongoOperationLogStore store;
  private final ApplicationJpaRepository applications;
  private final PermissionCheckUseCase permissions;
  private final ProtectedData protection;

  /** 在业务事务外记录最终结果，排除只读操作和接入应用的日志用例。 */
  @Around("execution(* com.rbac2.unified.service.port..*UseCase+.*(..))"
      + " && !execution(* com.rbac2.unified.service.port.audit.AuditLogUseCase+.*(..))"
      + " && !execution(* get*(..)) && !execution(* list*(..)) && !execution(* check*(..))"
      + " && !execution(* lookup*(..)) && !execution(* preview*(..)) && !execution(* authenticate(..))")
  public Object record(ProceedingJoinPoint call) throws Throwable {
    String action = call.getSignature().getName();
    // 登录尚未建立本次会话，不能把提交的账号或先前会话当作操作人。
    ActorSnapshot actor = "login".equals(action) ? null : currentActor();
    AuditOutcome outcome = AuditOutcome.FAILURE;
    try {
      Object result = call.proceed();
      outcome = AuditOutcome.SUCCESS;
      return result;
    } finally {
      writeInternal(action, actor, outcome);
    }
  }

  /** 在退出或变更自身资料、角色之前保存身份快照，身份不可用时仍记录操作结果。 */
  private ActorSnapshot currentActor() {
    try {
      IdentityCurrentUserResult user = permissions.getIdentityCurrentUser();
      return new ActorSnapshot(Long.valueOf(user.subject()), user.no(), protection.encrypt(user.name()), user.roles());
    } catch (RuntimeException error) {
      log.warn("无法获取操作人快照，异常类型 {}", error.getClass().getSimpleName());
      return null;
    }
  }

  /** 内部日志统一归属权限中心，日志故障不能覆盖业务返回值或原异常。 */
  private void writeInternal(String action, ActorSnapshot actor, AuditOutcome outcome) {
    try {
      Instant occurredAt = Instant.now();
      Long applicationId = applications.findByCode(PERMISSION_CENTER).orElseThrow().getId();
      OperationLogDocument entry = new OperationLogDocument(
          null, Source.INTERNAL, applicationId, PERMISSION_CENTER, null, actor, occurredAt,
          action, null, null, null, null, null, outcome, null);
      store.insert(entry);
    } catch (RuntimeException error) {
      log.error("操作日志写入失败，操作 {}，异常类型 {}", action, error.getClass().getSimpleName());
    }
  }
}
