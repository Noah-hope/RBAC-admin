package com.rbac2.webflux.infrastructure.persistence.repository;

import com.rbac2.webflux.infrastructure.persistence.entity.SessionEntity;
import org.springframework.data.r2dbc.repository.Query;
import org.springframework.data.repository.Repository;
import reactor.core.publisher.Mono;

/** 会话的只读数据库操作。 */
public interface SessionR2dbcRepository extends Repository<SessionEntity, byte[]> {
  /** 按二进制摘要定位会话。 */
  @Query("SELECT * FROM sys_session WHERE token_hash = :tokenHash")
  Mono<SessionEntity> findByTokenHash(byte[] tokenHash);
}
