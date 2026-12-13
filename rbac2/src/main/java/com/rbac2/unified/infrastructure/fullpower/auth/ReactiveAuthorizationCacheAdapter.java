package com.rbac2.unified.infrastructure.fullpower.auth;

import com.rbac2.unified.service.fullpower.domain.gateway.ReactiveAuthorizationCache;
import com.rbac2.unified.service.fullpower.domain.model.ReactiveAccountAccess.Access;
import com.rbac2.unified.service.port.auth.gateway.AuthorizationCache;
import lombok.RequiredArgsConstructor;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Profile;
import org.springframework.stereotype.Service;
import reactor.core.publisher.Mono;
import reactor.core.scheduler.Schedulers;

/** 将共享缓存的阻塞读写移出 WebFlux 事件循环。 */
@Service
@Profile("fullpower")
@ConditionalOnProperty(name = "rbac.authorization.reactive.enabled", havingValue = "true")
@RequiredArgsConstructor
public class ReactiveAuthorizationCacheAdapter implements ReactiveAuthorizationCache {
  private final AuthorizationCache cache;

  /** 使用当前快照版本读取或填充缓存。 */
  @Override
  public <T> Mono<T> read(Access data, String name, Class<T> type, T value, Object... extra) {
    return Mono.fromCallable(() -> cache.readAtRevision(data.revision(), "fullpower:reactive:" + name,
        type, () -> value, data.account().id(), data.app().id(), extra)).subscribeOn(Schedulers.boundedElastic());
  }
}
