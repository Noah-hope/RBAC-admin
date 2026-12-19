package com.rbac2.webflux.infrastructure.config;

import com.rbac2.webflux.service.fullpower.domain.collaboration.LoginSessionDependencies;
import com.rbac2.webflux.service.fullpower.domain.collaboration.UserDependencies;
import java.time.Duration;
import java.util.Set;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Import;
import org.springframework.data.redis.cache.RedisCacheConfiguration;
import org.springframework.data.redis.cache.RedisCacheManager;
import org.springframework.data.redis.connection.RedisConnectionFactory;
import org.springframework.data.redis.serializer.RedisSerializationContext;
import org.springframework.data.redis.serializer.StringRedisSerializer;

/** 装配领域协作者与双工程共用的授权缓存。 */
@Configuration(proxyBeanMethods = false)
@Import({LoginSessionDependencies.class, UserDependencies.class})
public class InfrastructureConfiguration {
  /** 与 MVC 共用默认键前缀、五分钟有效期和 UTF-8 字符串值。 */
  @Bean
  RedisCacheManager cacheManager(RedisConnectionFactory connections) {
    RedisCacheConfiguration config = RedisCacheConfiguration.defaultCacheConfig()
        .disableCachingNullValues().entryTtl(Duration.ofMinutes(5))
        .serializeValuesWith(RedisSerializationContext.SerializationPair.fromSerializer(StringRedisSerializer.UTF_8));
    return RedisCacheManager.builder(connections)
        .cacheDefaults(config)
        .initialCacheNames(Set.of("rbac:auth"))
        .disableCreateOnMissingCache()
        .build();
  }
}
