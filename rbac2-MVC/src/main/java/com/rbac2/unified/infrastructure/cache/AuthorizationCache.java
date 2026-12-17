package com.rbac2.unified.infrastructure.cache;

import com.fasterxml.jackson.databind.JavaType;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.rbac2.unified.infrastructure.security.ProtectedData;
import com.rbac2.unified.service.port.auth.TokenService;
import com.rbac2.unified.service.port.common.AuthorizationCacheInvalidator;
import com.rbac2.unified.service.port.common.CurrentIdentity;
import com.rbac2.unified.service.port.common.CurrentIdentityGateway;
import java.util.Base64;
import java.util.HexFormat;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.aspectj.lang.ProceedingJoinPoint;
import org.aspectj.lang.annotation.AfterReturning;
import org.aspectj.lang.annotation.Around;
import org.aspectj.lang.annotation.Aspect;
import org.aspectj.lang.reflect.MethodSignature;
import org.springframework.cache.Cache;
import org.springframework.cache.CacheManager;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Component;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;

/** 会话每次认证，四个高频查询按用户、应用、方法及参数隔离。 */
@Aspect
@Component
@RequiredArgsConstructor
public class AuthorizationCache implements AuthorizationCacheInvalidator {
  private static final String VERSION = "rbac:auth:version:";
  private final CacheManager caches;
  private final StringRedisTemplate redis;
  private final CurrentIdentityGateway identities;
  private final ObjectMapper json;
  private final ProtectedData protection;
  private final TokenService tokens;

  /** 三套实现共用同一写入失效策略。 */
  @AfterReturning("execution(* com.rbac2.unified.service.port..*UseCase+.*(..))"
      + " && (execution(* create*(..)) || execution(* update*(..)) || execution(* delete*(..))"
      + " || execution(* change*(..)) || execution(* replace*(..)) || execution(* batch*(..)))")
  public void invalidateAfterWrite() {
    invalidateAllAuthorizations();
  }

  /** 仅清理退出令牌的专属数据。 */
  @AfterReturning("execution(* com.rbac2.unified.service.port.auth.SessionUseCase+.logout(..)) && args(token)")
  public void afterLogout(String token) {
    invalidateSession(tokens.hashToken(token));
  }

  /** 仅缓存成功结果，身份资料以密文写入 Redis。 */
  @Around("execution(* com.rbac2.unified.service.port.auth.PermissionCheckUseCase+.*(..))")
  public Object read(ProceedingJoinPoint call) throws Throwable {
    CurrentIdentity identity = identities.currentIdentity();
    MethodSignature method = (MethodSignature) call.getSignature();
    String key = identity.userId() + ":" + identity.applicationCode() + ":"
        + version("all") + ":" + version("user:" + identity.userId()) + ":"
        + method.getName() + ":" + json.writeValueAsString(call.getArgs());
    Cache cache = caches.getCache("rbac:auth");
    String value = cache.get(key, String.class);
    if (value != null) {
      JavaType type = json.constructType(method.getMethod().getGenericReturnType());
      return json.readValue(protection.decrypt(Base64.getDecoder().decode(value)), type);
    }
    Object result = call.proceed();
    cache.put(key, Base64.getEncoder().encodeToString(protection.encrypt(json.writeValueAsString(result))));
    return result;
  }

  private String version(String scope) {
    return redis.opsForValue().get(VERSION + scope);
  }

  @Override
  public void invalidateUser(Long userId) {
    rotate("user:" + userId);
  }

  @Override
  public void invalidateApplication(Long applicationId) {
    // 会话只携带应用编码，应用删除后无法再从 ID 解析编码。
    invalidateAllAuthorizations();
  }

  @Override
  public void invalidateAllAuthorizations() {
    rotate("all");
  }

  @Override
  public void invalidateSession(byte[] tokenHash) {
    String key = HexFormat.of().formatHex(tokenHash);
    afterCommit(() -> caches.getCache("rbac:session").evict(key));
  }

  private void rotate(String scope) {
    afterCommit(() -> redis.opsForValue().set(VERSION + scope, UUID.randomUUID().toString()));
  }

  private void afterCommit(Runnable action) {
    if (TransactionSynchronizationManager.isSynchronizationActive()) {
      TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
        @Override
        public void afterCommit() {
          action.run();
        }
      });
    } else {
      action.run();
    }
  }
}
