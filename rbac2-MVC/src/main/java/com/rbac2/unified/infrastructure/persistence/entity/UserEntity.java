package com.rbac2.unified.infrastructure.persistence.entity;

import com.rbac2.unified.service.port.common.ResourceStatus;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

/** 用户（sys_user）。 */
@Entity
@Table(name = "sys_user")
@Getter
@Setter
@NoArgsConstructor
public class UserEntity {

  @Id
  @GeneratedValue(strategy = GenerationType.IDENTITY)
  @Column(name = "id", nullable = false)
  private Long id;

  @Column(name = "department_id", nullable = false)
  private Long departmentId;

  @Column(name = "username", nullable = false, unique = true, length = 32)
  private String username;

  @JdbcTypeCode(SqlTypes.CHAR)
  @Column(name = "password_hash", nullable = false, length = 60)
  private String passwordHash;

  @Column(name = "name_ciphertext", nullable = false, length = 255)
  private byte[] nameCiphertext;

  @Column(name = "phone_ciphertext", nullable = false, length = 255)
  private byte[] phoneCiphertext;

  @Enumerated(EnumType.STRING)
  @JdbcTypeCode(SqlTypes.VARCHAR)
  @Column(name = "status", nullable = false, length = 8)
  private ResourceStatus status;

  @JdbcTypeCode(SqlTypes.BINARY)
  @Column(name = "profile_mac", nullable = false, length = 32)
  private byte[] profileMac;

  @JdbcTypeCode(SqlTypes.BINARY)
  @Column(name = "role_set_mac", nullable = false, length = 32)
  private byte[] roleSetMac;
}
