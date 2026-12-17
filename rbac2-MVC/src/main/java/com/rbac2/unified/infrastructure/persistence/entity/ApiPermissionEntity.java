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

/** 接口关联权限（sys_api_permission）。 */
@Entity
@Table(name = "sys_api_permission",
    indexes = @Index(columnList = "permission_id"))
@IdClass(ApiPermissionEntity.Key.class)
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
public class ApiPermissionEntity {

  @Id
  @Column(name = "api_id", nullable = false)
  private Long apiId;

  @Id
  @Column(name = "permission_id", nullable = false)
  private Long permissionId;

  /** 与数据库联合主键一致。 */
  @Getter
  @NoArgsConstructor
  @AllArgsConstructor
  @EqualsAndHashCode
  public static class Key implements Serializable {
    private Long apiId;
    private Long permissionId;
  }
}
