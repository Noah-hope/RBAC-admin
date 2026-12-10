package com.rbac.rbac1unified.service.ddd.data;

import com.rbac.rbac1unified.config.AuthorizationCacheStore;
import com.rbac.rbac1unified.service.ddd.application.auth.AuthorizationCache;
import java.util.function.Supplier;
import lombok.RequiredArgsConstructor;
import org.springframework.context.annotation.Profile;
import org.springframework.stereotype.Component;

/** 将 DDD 权限查询接入共用 Redis 缓存基础设施。 */
@Component
@Profile("ddd")
@RequiredArgsConstructor
class AuthorizationCacheAdapter implements AuthorizationCache {
  private final AuthorizationCacheStore store;

  @Override
  public <T> T read(String query, Class<T> resultType, Supplier<T> compute, Object... arguments) {
    return store.read("ddd:" + query, resultType, compute, arguments);
  }
}
