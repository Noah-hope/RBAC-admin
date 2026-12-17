package com.rbac2.unified.infrastructure.persistence.entity;

import com.rbac2.unified.service.port.common.ResourceStatus;
import com.rbac2.unified.service.port.permission.PermissionType;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import jakarta.persistence.UniqueConstraint;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

/** 权限（sys_permission）。 */
@Entity
@Table(name = "sys_permission",
    uniqueConstraints = @UniqueConstraint(columnNames = {"application_id", "code"}))
@Getter
@Setter
@NoArgsConstructor
public class PermissionEntity {

  @Id
  @GeneratedValue(strategy = GenerationType.IDENTITY)
  @Column(name = "id", nullable = false)
  private Long id;

  @Column(name = "application_id", nullable = false)
  private Long applicationId;

  @Column(name = "parent_id")
  private Long parentId;

  @Column(name = "code", nullable = false, length = 96)
  private String code;

  @Column(name = "name", nullable = false, length = 64)
  private String name;

  @Enumerated(EnumType.STRING)
  @JdbcTypeCode(SqlTypes.VARCHAR)
  @Column(name = "type", nullable = false, length = 8)
  private PermissionType type;

  @Enumerated(EnumType.STRING)
  @JdbcTypeCode(SqlTypes.VARCHAR)
  @Column(name = "status", nullable = false, length = 8)
  private ResourceStatus status;
}
