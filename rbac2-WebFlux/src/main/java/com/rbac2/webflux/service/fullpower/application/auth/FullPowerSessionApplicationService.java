package com.rbac2.webflux.service.fullpower.application.auth;

import com.rbac2.webflux.service.port.auth.SessionUseCase;
import com.rbac2.webflux.service.port.auth.result.AuthenticatedSessionResult;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import reactor.core.publisher.Mono;

/** 内部会话认证的独立只读事务。 */
@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class FullPowerSessionApplicationService implements SessionUseCase {
  private final SessionCatalogService catalog;

  /** 校验权限管理工程签发的会话。 */
  @Override
  public Mono<AuthenticatedSessionResult> authenticate(String token) {
    return catalog.authenticate(token);
  }
}
