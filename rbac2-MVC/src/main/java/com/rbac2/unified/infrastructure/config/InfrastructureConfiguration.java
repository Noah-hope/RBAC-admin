package com.rbac2.unified.infrastructure.config;

import com.rbac2.unified.infrastructure.security.ApiPermissionInterceptor;
import com.rbac2.unified.infrastructure.security.ApiPermissionWebConfiguration;
import com.rbac2.unified.infrastructure.security.SessionAuthentication;
import com.rbac2.unified.service.fullpower.domain.collaboration.ApiDependencies;
import com.rbac2.unified.service.fullpower.domain.collaboration.AuditLogDependencies;
import com.rbac2.unified.service.fullpower.domain.collaboration.AuthorizationRuleDependencies;
import com.rbac2.unified.service.fullpower.domain.collaboration.BusinessApplicationDependencies;
import com.rbac2.unified.service.fullpower.domain.collaboration.DepartmentDependencies;
import com.rbac2.unified.service.fullpower.domain.collaboration.LoginSessionDependencies;
import com.rbac2.unified.service.fullpower.domain.collaboration.PermissionDependencies;
import com.rbac2.unified.service.fullpower.domain.collaboration.RoleDependencies;
import com.rbac2.unified.service.fullpower.domain.collaboration.UserDependencies;
import com.rbac2.unified.service.port.auth.SessionUseCase;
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

/** 装配 MVC 鉴权、FullPower 协作者和 Redis 缓存。 */
@Configuration(proxyBeanMethods = false)
@Import({
    ApiPermissionInterceptor.class,
    ApiPermissionWebConfiguration.class,
    ApiDependencies.class,
    AuditLogDependencies.class,
    AuthorizationRuleDependencies.class,
    BusinessApplicationDependencies.class,
    DepartmentDependencies.class,
    LoginSessionDependencies.class,
    PermissionDependencies.class,
    RoleDependencies.class,
    UserDependencies.class
})
public class InfrastructureConfiguration {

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
