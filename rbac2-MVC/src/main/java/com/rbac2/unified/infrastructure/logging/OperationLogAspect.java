package com.rbac2.unified.infrastructure.logging;

import com.rbac2.unified.service.port.common.CurrentIdentityGateway;
import java.time.Instant;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.aspectj.lang.ProceedingJoinPoint;
import org.aspectj.lang.annotation.Around;
import org.aspectj.lang.annotation.Aspect;
import org.springframework.core.annotation.Order;
import org.springframework.dao.DataAccessException;
import org.springframework.data.mongodb.core.MongoTemplate;
import org.springframework.data.mongodb.core.mapping.Field;
import org.springframework.stereotype.Component;

/** 写操作记录方法名和结果，排除参数、响应、凭据和异常详情。 */
@Slf4j
@Aspect
@Component
@Order(0)
@RequiredArgsConstructor
public class OperationLogAspect {
  private final MongoTemplate mongo;
  private final CurrentIdentityGateway identities;

  /** 在应用事务外记录最终结果。 */
  @Around("execution(* com.rbac2.unified.service.port..*UseCase+.*(..))"
      + " && !execution(* get*(..)) && !execution(* list*(..)) && !execution(* check*(..))"
      + " && !execution(* lookup*(..)) && !execution(* preview*(..)) && !execution(* authenticate(..))")
  public Object record(ProceedingJoinPoint call) throws Throwable {
    String action = call.getSignature().getName();
    Long actor = action.equals("login") ? null : identities.currentIdentity().userId();
    boolean success = false;
    try {
      Object result = call.proceed();
      success = true;
      return result;
    } finally {
      try {
        mongo.insert(new Entry(actor, action, Instant.now(), success ? "SUCCESS" : "FAILURE"), "operation_logs");
      } catch (DataAccessException error) {
        log.error("操作日志写入失败，操作 {}，异常类型 {}", action, error.getClass().getSimpleName());
      }
    }
  }

  /** 操作日志快照。 */
  private record Entry(
      @Field("actor_user_id")
      Long actorUserId,
      String action,
      @Field("occurred_at")
      Instant occurredAt,
      String result) {
  }
}
