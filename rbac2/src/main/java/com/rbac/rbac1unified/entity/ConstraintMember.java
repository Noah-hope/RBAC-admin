package com.rbac.rbac1unified.entity;

import jakarta.persistence.*;
import lombok.Getter;
import lombok.Setter;

/** 规则成员按关系类型引用角色或权限。 */
@Entity
@Table(name = "sys_constraint_member")
@Getter
@Setter
public class ConstraintMember {
  @Id
  @GeneratedValue(strategy = GenerationType.IDENTITY)
  private Long id;

  @Column(nullable = false)
  private Long constraintId;

  private Long roleId;
  private Long permissionId;

  /** 使用规则关系所指的成员 ID。 */
  public long memberId() {
    return roleId == null ? permissionId : roleId;
  }
}
