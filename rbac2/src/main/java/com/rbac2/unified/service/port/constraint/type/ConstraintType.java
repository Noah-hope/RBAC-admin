package com.rbac2.unified.service.port.constraint.type;

/** 授权约束的关系和规则类型。 */
public final class ConstraintType {
  private ConstraintType() {}

  /** 约束所使用的授权关系。 */
  public enum Relation {
    USER_ROLE, ROLE_PERMISSION
  }

  /** 规则类型及其校验范围。 */
  public enum Type {
    CARDINALITY,
    MUTUAL_EXCLUSION,
    CO_OCCURRENCE
  }
}
