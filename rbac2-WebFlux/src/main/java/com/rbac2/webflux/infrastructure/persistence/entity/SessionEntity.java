package com.rbac2.webflux.infrastructure.persistence.entity;

import java.time.LocalDateTime;
import org.springframework.data.annotation.Id;
import org.springframework.data.relational.core.mapping.Table;

/** 会话归属与 UTC 到期时间的只读映射。 */
@Table("sys_session")
public record SessionEntity(
    @Id
    byte[] tokenHash,
    Long userId,
    Long applicationId,
    LocalDateTime expiresAt) {
  /** 避免输出账号、密码散列和会话数据。 */
  @Override
  public String toString() {
    return "SessionEntity[已隐藏]";
  }
}
