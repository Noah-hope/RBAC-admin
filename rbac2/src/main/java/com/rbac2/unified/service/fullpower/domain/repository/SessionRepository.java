package com.rbac2.unified.service.fullpower.domain.repository;

import com.rbac2.unified.service.fullpower.domain.model.SessionAccess.Session;
import java.time.Instant;
import java.util.Optional;

/** 读取和撤销令牌对应的服务端会话。 */
public interface SessionRepository {

  /** 读取令牌对应的会话及可用账号。 */
  Optional<Session> find(String token, Instant now);

  /** 撤销指定令牌对应的会话。 */
  boolean revoke(String token);
}
