package com.rbac2.unified.infrastructure.persistence.entity;

import cn.edu.xmu.clonefactory.CopyFrom;
import com.rbac2.unified.service.port.role.command.ConfigureRoleCommand;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import jakarta.persistence.UniqueConstraint;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import org.hibernate.annotations.ColumnDefault;

/** sys_role 表的一行：业务角色或预置管理角色，名称唯一。 */
@CopyFrom(ConfigureRoleCommand.class)
@Entity
@Table(
    name = "sys_role",
    uniqueConstraints = {
      @UniqueConstraint(name = "uq_role_name", columnNames = {"name"})
    })
@Getter
@Setter
@NoArgsConstructor
public class Role {

  /** 角色类型：业务角色，可配置权限和继承关系。 */
  public static final String BUSINESS = "BUSINESS";

  /** 角色类型：预置的总管理员角色。 */
  public static final String TOTAL_ADMIN = "TOTAL_ADMIN";

  /** 角色类型：预置的部门管理员角色。 */
  public static final String DEPARTMENT_ADMIN = "DEPARTMENT_ADMIN";

  /** 停用时保留直接配置，由有效授权计算过滤。 */
  @Column(nullable = false, length = 8)
  @ColumnDefault("'ACTIVE'")
  private String status = UserAccount.ACTIVE;

  @Id
  @GeneratedValue(strategy = GenerationType.IDENTITY)
  private Long id;

  @Column(nullable = false, length = 24)
  private String name;

  @Column(nullable = false, length = 48)
  private String description;

  @Column(nullable = false, length = 16)
  private String roleType;

  @Column(length = 32, columnDefinition = "BINARY(32)")
  private byte[] permissionSetMac;
}
