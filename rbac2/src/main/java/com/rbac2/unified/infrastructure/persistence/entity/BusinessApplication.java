package com.rbac2.unified.infrastructure.persistence.entity;

import cn.edu.xmu.clonefactory.CopyFrom;
import com.rbac2.unified.service.port.app.command.CreateApplicationCommand;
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

/** sys_application 表的一行：接入权限中心的业务应用，名称和应用标识各自唯一。 */
@CopyFrom(CreateApplicationCommand.class)
@Entity
@Table(
    name = "sys_application",
    uniqueConstraints = {
      @UniqueConstraint(name = "uq_application_code", columnNames = {"code"}),
      @UniqueConstraint(name = "uq_application_name", columnNames = {"name"})
    })
@Getter
@Setter
@NoArgsConstructor
public class BusinessApplication {

  /** 权限中心自身的应用标识，该应用的权限自动授予总管理员。 */
  public static final String PERMISSION_CENTER = "permission-center";

  /** 停用时保留直接配置，由有效授权计算过滤。 */
  @Column(nullable = false, length = 8)
  @ColumnDefault("'ACTIVE'")
  private String status = UserAccount.ACTIVE;

  @Id
  @GeneratedValue(strategy = GenerationType.IDENTITY)
  private Long id;

  @Column(nullable = false, length = 24)
  private String name;

  @Column(nullable = false, length = 64)
  @CopyFrom.Exclude(CreateApplicationCommand.class)
  private String code;

  /** 运维配置的角色码模式，常规应用资料更新不修改此开关。 */
  @Column(name = "role_codes_enabled", nullable = false, insertable = false, updatable = false)
  @ColumnDefault("false")
  private boolean roleCodesEnabled;
}
