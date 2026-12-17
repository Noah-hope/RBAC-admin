package com.rbac2.unified.infrastructure.persistence.entity;

import com.rbac2.unified.service.port.common.ResourceStatus;
import com.rbac2.unified.service.port.constraint.TargetType;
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

/** 授权约束（sys_constraint_rule）。 */
@Entity
@Table(name = "sys_constraint_rule")
@Getter
@Setter
@NoArgsConstructor
public class ConstraintRuleEntity {

  @Id
  @GeneratedValue(strategy = GenerationType.IDENTITY)
  @Column(name = "id", nullable = false)
  private Long id;

  @Column(name = "name", nullable = false, length = 24)
  private String name;

  @Column(name = "kind", nullable = false, length = 24)
  private String kind;

  @Column(name = "max_count", columnDefinition = "INT UNSIGNED")
  private Integer maxCount;

  @Enumerated(EnumType.STRING)
  @JdbcTypeCode(SqlTypes.VARCHAR)
  @Column(name = "status", nullable = false, length = 8)
  private ResourceStatus status;

  @Enumerated(EnumType.STRING)
  @JdbcTypeCode(SqlTypes.CHAR)
  @Column(name = "target_type", nullable = false, length = 2)
  private TargetType targetType;
}
