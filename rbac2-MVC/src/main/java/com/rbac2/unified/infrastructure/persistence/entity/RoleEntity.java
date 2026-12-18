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

/** 角色（sys_role）。 */
@Entity
@Table(name = "sys_role")
@Getter
@Setter
@NoArgsConstructor
public class RoleEntity {

  @Id
  @GeneratedValue(strategy = GenerationType.IDENTITY)
  @Column(name = "id", nullable = false)
  private Long id;

  @Column(name = "name", nullable = false, unique = true, length = 64)
  private String name;

  @Column(name = "description", length = 255)
  private String description;

  @Enumerated(EnumType.STRING)
  @JdbcTypeCode(SqlTypes.VARCHAR)
  @Column(name = "status", nullable = false, length = 8)
  private ResourceStatus status;

  @JdbcTypeCode(SqlTypes.BINARY)
  @Column(name = "permission_set_mac", nullable = false, length = 32)
  private byte[] permissionSetMac;
}
