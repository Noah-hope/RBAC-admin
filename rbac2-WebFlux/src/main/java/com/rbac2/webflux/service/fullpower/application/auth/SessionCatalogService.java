package com.rbac2.webflux.service.fullpower.application.auth;

import com.rbac2.webflux.service.fullpower.domain.collaboration.LoginSessionDependencies;
import com.rbac2.webflux.service.fullpower.domain.model.LoginSession;
import com.rbac2.webflux.service.fullpower.domain.repository.LoginSessionRepository;
import com.rbac2.webflux.service.port.auth.TokenService;
import com.rbac2.webflux.service.port.auth.TokenService.VerifiedToken;
import com.rbac2.webflux.service.port.auth.result.AuthenticatedSessionResult;
import com.rbac2.webflux.service.port.error.BusinessException;
import java.time.Instant;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import reactor.core.publisher.Mono;

/** 核验令牌、加载入口会话并装配认证所需的协作者。 */
@Service
@RequiredArgsConstructor
public class SessionCatalogService {
  private final TokenService tokens;
  private final LoginSessionRepository sessions;
  private final LoginSessionDependencies dependencies;

  /** 每次订阅独立校验令牌，只有验签成功才查库。 */
  public Mono<AuthenticatedSessionResult> authenticate(String token) {
    return Mono.defer(() -> authenticateSession(tokens.verify(token)));
  }

  /** 会话加载完成后，按当时的时间核对有效期和令牌归属。 */
  private Mono<AuthenticatedSessionResult> authenticateSession(VerifiedToken token) {
    return load(token.hash())
        .flatMap(session -> session.authenticate(token, Instant.now())
            .map(app -> new AuthenticatedSessionResult(session.getUserId(), app.code())));
  }

  /** 会话缺失视为失效，仅给加载成功的会话装配协作者。 */
  private Mono<LoginSession> load(byte[] hash) {
    return sessions.findByTokenHash(hash)
        .switchIfEmpty(Mono.error(BusinessException.unauthenticated("会话已失效")))
        .map(session -> session.attach(dependencies));
  }
}
