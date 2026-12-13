package com.rbac2.unified.service.fullpower.domain.gateway;

import com.rbac2.unified.service.fullpower.domain.model.ReactiveAccountAccess.Access;
import reactor.core.publisher.Mono;

/** 异步读取与当前授权快照版本一致的缓存。 */
public interface ReactiveAuthorizationCache {
  /** 使用当前快照版本读取或填充缓存。 */
  <T> Mono<T> read(Access data, String name, Class<T> type, T value, Object... extra);
}
