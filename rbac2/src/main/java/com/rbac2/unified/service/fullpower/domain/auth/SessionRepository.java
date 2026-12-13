package com.rbac2.unified.service.fullpower.domain.auth;

import java.time.Instant;
import java.util.List;
import java.util.Optional;

/** 读取和撤销令牌对应的服务端会话。 */
public interface SessionRepository {
  /** 当前会话与所属账号，用于校验有效期、身份和管理角色。 */
  record Session(long userId, Instant expiresAt, Account account) {}

  /** 读取会话所需的账号状态及受保护身份。 */
  record Account(String username, String name, Long departmentId, List<String> managementRoles) {}

  /** 读取令牌对应的会话及可用账号。 */
  Optional<Session> find(String token, Instant now);

  /** 撤销指定令牌对应的会话。 */
  boolean revoke(String token);
}
