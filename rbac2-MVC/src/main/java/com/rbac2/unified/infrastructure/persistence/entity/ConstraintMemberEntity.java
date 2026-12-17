package com.rbac2.unified.infrastructure.persistence.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.IdClass;
import jakarta.persistence.Table;
import java.io.Serializable;
import lombok.AllArgsConstructor;
import lombok.EqualsAndHashCode;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

/** 约束成员（sys_constraint_member）。 */
@Entity
@Table(name = "sys_constraint_member")
@IdClass(ConstraintMemberEntity.Key.class)
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
public class ConstraintMemberEntity {

  @Id
  @Column(name = "rule_id", nullable = false)
  private Long ruleId;

  @Id
  @Column(name = "member_id", nullable = false)
  private Long memberId;

  @Enumerated(EnumType.STRING)
  @JdbcTypeCode(SqlTypes.VARCHAR)
  @Column(name = "member_kind", nullable = false, length = 12)
  private MemberKind memberKind;

  /** 成员用途，成员标识的类型由规则的 targetType 决定。 */
  public enum MemberKind {
    MEMBER, DEPENDENT, REQUIRED
  }

  /** 与数据库联合主键一致。 */
  @Getter
  @NoArgsConstructor
  @AllArgsConstructor
  @EqualsAndHashCode
  public static class Key implements Serializable {
    private Long ruleId;
    private Long memberId;
  }
}
