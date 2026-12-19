package com.rbac2.webflux.infrastructure.cache;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.JavaType;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.rbac2.webflux.infrastructure.security.ProtectedData;
import com.rbac2.webflux.service.port.common.CurrentIdentity;
import com.rbac2.webflux.service.port.common.CurrentIdentityGateway;
import java.util.Base64;
import java.util.concurrent.CompletableFuture;
import java.util.function.Supplier;
import lombok.RequiredArgsConstructor;
import org.aspectj.lang.ProceedingJoinPoint;
import org.aspectj.lang.annotation.Around;
import org.aspectj.lang.annotation.Aspect;
import org.aspectj.lang.reflect.MethodSignature;
import org.springframework.cache.Cache;
import org.springframework.cache.CacheManager;
import org.springframework.core.annotation.Order;
import org.springframework.data.redis.core.ReactiveStringRedisTemplate;
import org.springframework.stereotype.Component;
import reactor.core.publisher.Mono;

/** 已认证查询的异步读缓存，沿用 MVC 的授权版本和加密结果格式。 */
@Aspect
@Component
@Order(0)
@RequiredArgsConstructor
public class AuthorizationCache {
  private static final String VERSION = "rbac:auth:version:";
  private final CacheManager caches;
  private final ReactiveStringRedisTemplate redis;
  private final CurrentIdentityGateway identities;
  private final ObjectMapper json;
  private final ProtectedData protection;

  /** 在事务外读取版本，未命中时才订阅原查询并启动其只读事务。 */
  @Around("execution(* com.rbac2.webflux.service.port.auth.PermissionCheckUseCase+.*(..))")
  public Mono<?> read(ProceedingJoinPoint call) throws Throwable {
    MethodSignature method = (MethodSignature) call.getSignature();
    JavaType resultType = json.constructType(method.getMethod().getGenericReturnType()).containedType(0);
    String suffix = method.getName() + ":" + serialize(call.getArgs());
    Mono<?> query = (Mono<?>) call.proceed();
    return identities.currentIdentity()
        .flatMap(identity -> cacheKey(identity, suffix))
        .flatMap(key -> retrieve(key, query))
        .map(encrypted -> decode(encrypted, resultType));
  }

  /** 全局和用户版本独立读取，键的字段顺序与 MVC 一致。 */
  private Mono<String> cacheKey(CurrentIdentity identity, String suffix) {
    Mono<String> globalVersion = version("all");
    Mono<String> userVersion = version("user:" + identity.userId());
    return Mono.zip(globalVersion, userVersion, (global, user) ->
        identity.userId() + ":" + identity.applicationCode() + ":" + global + ":" + user + ":" + suffix);
  }

  /** 不存在的版本沿用 MVC 拼接得到的字符串 null。 */
  private Mono<String> version(String scope) {
    return redis.opsForValue().get(VERSION + scope)
        .defaultIfEmpty("null");
  }

  /** Spring Cache 使用异步加载器，跨 CompletableFuture 边界显式传递本次订阅的身份。 */
  private Mono<String> retrieve(String key, Mono<?> query) {
    Cache cache = caches.getCache("rbac:auth");
    return Mono.deferContextual(context -> {
      Supplier<CompletableFuture<String>> loadOnMiss = () -> query
          .map(this::encode)
          .contextWrite(context)
          .toFuture();
      return Mono.fromFuture(cache.retrieve(key, loadOnMiss));
    });
  }

  private String encode(Object result) {
    return Base64.getEncoder().encodeToString(protection.encrypt(serialize(result)));
  }

  private String serialize(Object value) {
    try {
      return json.writeValueAsString(value);
    } catch (JsonProcessingException error) {
      throw new IllegalStateException("授权缓存编码失败", error);
    }
  }

  /** 从 Mono 的实际载荷类型恢复列表、布尔值或身份结果。 */
  private Object decode(String value, JavaType resultType) {
    try {
      return json.readValue(protection.decrypt(Base64.getDecoder().decode(value)), resultType);
    } catch (JsonProcessingException error) {
      throw new IllegalStateException("授权缓存解码失败", error);
    }
  }
}
