package com.rbac.rbac1unified.entity;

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
  /** 约束所使用的授权关系。 */
  public enum Relation {
    USER_ROLE, ROLE_PERMISSION
  }

  /** 规则类型与成员集合判定。 */
  public enum Type {
    CARDINALITY(true, false, false, (present, members, limit) -> present > limit),
    MUTUAL_EXCLUSION(false, true, false, (present, members, limit) -> present > 1),
    CO_OCCURRENCE(false, false, true, (present, members, limit) -> present > 0 && present < members);

    private final boolean countsHolders;
    private final boolean checksInheritance;
    private final boolean reportsMissing;
    private final Check check;

    Type(boolean countsHolders, boolean checksInheritance, boolean reportsMissing, Check check) {
      this.countsHolders = countsHolders;
      this.checksInheritance = checksInheritance;
      this.reportsMissing = reportsMissing;
      this.check = check;
    }

    /** 此规则统计角色或权限的占用人数，而非同一主体的组内成员。 */
    public boolean countsHolders() {
      return countsHolders;
    }

    /** 此规则同时校验角色自身与祖先的组合。 */
    public boolean checksInheritance() {
      return checksInheritance;
    }

    /** 此规则的冲突信息展示缺失成员。 */
    public boolean reportsMissing() {
      return reportsMissing;
    }

    /** 使用当前规则的判定函数判断违反约束。 */
    public boolean violated(int present, int members, Integer limit) {
      return check.violated(present, members, limit);
    }

    /** 以项目数、组大小和可选上限定义一个独立规则。 */
    @FunctionalInterface
    private interface Check {
      boolean violated(int present, int members, Integer limit);
    }
  }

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
