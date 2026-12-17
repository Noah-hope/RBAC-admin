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

/** 角色直接获得的权限（sys_role_permission）。 */
@Entity
@Table(name = "sys_role_permission",
    indexes = @Index(columnList = "permission_id"))
@IdClass(RolePermissionEntity.Key.class)
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
public class RolePermissionEntity {

  @Id
  @Column(name = "role_id", nullable = false)
  private Long roleId;

  @Id
  @Column(name = "permission_id", nullable = false)
  private Long permissionId;

  /** 与数据库联合主键一致。 */
  @Getter
  @NoArgsConstructor
  @AllArgsConstructor
  @EqualsAndHashCode
  public static class Key implements Serializable {
    private Long roleId;
    private Long permissionId;
  }
}
