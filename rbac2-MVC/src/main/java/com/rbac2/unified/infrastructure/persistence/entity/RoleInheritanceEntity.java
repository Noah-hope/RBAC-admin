package com.rbac2.unified.infrastructure.persistence.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.IdClass;
import jakarta.persistence.Index;
import jakarta.persistence.Table;
import java.io.Serializable;
import lombok.AllArgsConstructor;
import lombok.EqualsAndHashCode;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

/** 角色直接继承关系（sys_role_inheritance）。 */
@Entity
@Table(name = "sys_role_inheritance",
    indexes = @Index(columnList = "parent_role_id"))
@IdClass(RoleInheritanceEntity.Key.class)
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
public class RoleInheritanceEntity {

  @Id
  @Column(name = "role_id", nullable = false)
  private Long roleId;

  @Id
  @Column(name = "parent_role_id", nullable = false)
  private Long parentRoleId;

  /** 与数据库联合主键一致。 */
  @Getter
  @NoArgsConstructor
  @AllArgsConstructor
  @EqualsAndHashCode
  public static class Key implements Serializable {
    private Long roleId;
    private Long parentRoleId;
  }
}
