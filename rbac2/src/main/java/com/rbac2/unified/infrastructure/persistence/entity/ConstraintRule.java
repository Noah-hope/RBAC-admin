package com.rbac2.unified.infrastructure.persistence.entity;

import com.rbac2.unified.service.port.constraint.type.ConstraintType.Relation;
import com.rbac2.unified.service.port.constraint.type.ConstraintType.Type;
import jakarta.persistence.*;
import lombok.Getter;
import lombok.Setter;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

/** 授权约束的名称、范围、状态及基数上限。 */
@Entity
@Table(name = "sys_constraint_rule")
@Getter
@Setter
public class ConstraintRule {
  @Id
  @GeneratedValue(strategy = GenerationType.IDENTITY)
  private Long id;

  @Column(nullable = false, length = 24)
  private String name;

  @Enumerated(EnumType.STRING)
  @JdbcTypeCode(SqlTypes.VARCHAR)
  @Column(name = "rule_type", nullable = false, length = 16)
  private Type type;

  @Enumerated(EnumType.STRING)
  @JdbcTypeCode(SqlTypes.VARCHAR)
  @Column(name = "relation_type", nullable = false, length = 16)
  private Relation relation;

  @Column(nullable = false, length = 8)
  private String status;

  @Column(name = "limit_value")
  private Integer limit;
}
