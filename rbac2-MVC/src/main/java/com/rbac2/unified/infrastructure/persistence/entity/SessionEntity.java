package com.rbac2.unified.infrastructure.persistence.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Index;
import jakarta.persistence.Table;
import java.time.Instant;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

/** 登录会话（sys_session）。 */
@Entity
@Table(name = "sys_session", indexes = @Index(columnList = "expires_at"))
@Getter
@Setter
@NoArgsConstructor
public class SessionEntity {

  @Id
  @JdbcTypeCode(SqlTypes.BINARY)
  @Column(name = "token_hash", nullable = false, length = 32)
  private byte[] tokenHash;

  @Column(name = "user_id", nullable = false)
  private Long userId;

  @Column(name = "application_id", nullable = false)
  private Long applicationId;

  @Column(name = "expires_at", nullable = false, columnDefinition = "DATETIME(6)")
  private Instant expiresAt;
}
