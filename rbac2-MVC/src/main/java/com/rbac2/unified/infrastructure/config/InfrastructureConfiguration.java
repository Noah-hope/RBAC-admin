package com.rbac2.unified.infrastructure.config;

import com.rbac2.unified.infrastructure.security.SessionAuthentication;
import com.rbac2.unified.service.fullpower.domain.collaboration.ApiDependencies;
import com.rbac2.unified.service.fullpower.domain.collaboration.AuthorizationRuleDependencies;
import com.rbac2.unified.service.fullpower.domain.collaboration.BusinessApplicationDependencies;
import com.rbac2.unified.service.fullpower.domain.collaboration.DepartmentDependencies;
import com.rbac2.unified.service.fullpower.domain.collaboration.LoginSessionDependencies;
import com.rbac2.unified.service.fullpower.domain.collaboration.PermissionDependencies;
import com.rbac2.unified.service.fullpower.domain.collaboration.RoleDependencies;
import com.rbac2.unified.service.fullpower.domain.collaboration.UserDependencies;
import com.rbac2.unified.service.port.auth.PermissionCheckUseCase;
import com.rbac2.unified.service.port.auth.SessionUseCase;
import com.rbac2.unified.service.port.common.Authorization;
import com.rbac2.unified.service.port.error.BusinessException;
import java.time.Duration;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Import;
import org.springframework.data.redis.cache.RedisCacheConfiguration;
import org.springframework.data.redis.cache.RedisCacheManager;
import org.springframework.data.redis.connection.RedisConnectionFactory;
import org.springframework.data.redis.serializer.RedisSerializationContext;
import org.springframework.data.redis.serializer.StringRedisSerializer;

/** 两个工程共享字符串缓存格式。 */
@Configuration(proxyBeanMethods = false)
@Import({
    ApiDependencies.class,
    AuthorizationRuleDependencies.class,
    BusinessApplicationDependencies.class,
    DepartmentDependencies.class,
    LoginSessionDependencies.class,
    PermissionDependencies.class,
    RoleDependencies.class,
    UserDependencies.class
})
public class InfrastructureConfiguration {

  /** 内部授权与接入应用复用同一套 API 鉴权，拒绝时统一终止业务操作。 */
  @Bean
  Authorization authorization(PermissionCheckUseCase checks) {
    return operationId -> {
      if (!checks.getApiAuthority(operationId)) {
        throw BusinessException.forbidden("无权执行该操作");
      }
    };
  }

  /** 延迟取得会话用例，避免其自身注入身份端口时形成循环。 */
  @Bean
  SessionAuthentication authentication(ObjectProvider<SessionUseCase> sessions) {
    return new SessionAuthentication(sessions);
  }

  /** 旧版本键由过期时间回收，撤权通过版本变化立即生效。 */
  @Bean
  RedisCacheManager cacheManager(RedisConnectionFactory connections) {
    RedisCacheConfiguration config = RedisCacheConfiguration.defaultCacheConfig()
        .disableCachingNullValues().entryTtl(Duration.ofMinutes(5))
        .serializeValuesWith(RedisSerializationContext.SerializationPair.fromSerializer(StringRedisSerializer.UTF_8));
    return RedisCacheManager.builder(connections).cacheDefaults(config).build();
  }
}
