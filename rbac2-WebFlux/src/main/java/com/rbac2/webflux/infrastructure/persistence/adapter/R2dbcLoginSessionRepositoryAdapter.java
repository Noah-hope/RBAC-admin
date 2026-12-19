package com.rbac2.webflux.infrastructure.persistence.adapter;

import com.rbac2.webflux.infrastructure.persistence.repository.SessionR2dbcRepository;
import com.rbac2.webflux.service.fullpower.domain.model.LoginSession;
import com.rbac2.webflux.service.fullpower.domain.repository.LoginSessionRepository;
import java.time.ZoneOffset;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Repository;
import reactor.core.publisher.Mono;

/** 使用 UTC 解读 MVC 持久化的 DATETIME。 */
@Repository
@RequiredArgsConstructor
public class R2dbcLoginSessionRepositoryAdapter implements LoginSessionRepository {
  private final SessionR2dbcRepository session;

  /** 按令牌摘要加载会话，不缓存会话有效性。 */
  @Override
  public Mono<LoginSession> findByTokenHash(byte[] hash) {
    return session.findByTokenHash(hash)
        .map(row -> new LoginSession(
            row.userId(), row.applicationId(), row.expiresAt().toInstant(ZoneOffset.UTC)));
  }
}
