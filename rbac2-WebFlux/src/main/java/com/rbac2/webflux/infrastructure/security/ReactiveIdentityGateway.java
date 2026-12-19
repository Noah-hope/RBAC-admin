package com.rbac2.webflux.infrastructure.security;

import com.rbac2.webflux.service.port.common.CurrentIdentity;
import com.rbac2.webflux.service.port.common.CurrentIdentityGateway;
import com.rbac2.webflux.service.port.error.BusinessException;
import java.util.Optional;
import org.springframework.stereotype.Component;
import reactor.core.publisher.Mono;

/** 每次订阅从 Reactor 上下文读取身份，跨线程不依赖线程变量。 */
@Component
public final class ReactiveIdentityGateway implements CurrentIdentityGateway {
  /** 只接受认证过滤器写入的身份。 */
  @Override
  public Mono<CurrentIdentity> currentIdentity() {
    return Mono.deferContextual(context -> {
      Optional<CurrentIdentity> identity = context.getOrEmpty(CurrentIdentity.class);
      return Mono.justOrEmpty(identity);
    }).switchIfEmpty(Mono.error(BusinessException.unauthenticated("未认证")));
  }
}
