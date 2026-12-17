package com.rbac2.unified.infrastructure.persistence.entity;

import com.rbac2.unified.service.port.common.RequestMethod;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import jakarta.persistence.UniqueConstraint;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

/** 接口（sys_api）。 */
@Entity
@Table(name = "sys_api", uniqueConstraints = {
    @UniqueConstraint(columnNames = {"application_id", "operation_id"}),
    @UniqueConstraint(columnNames = {"application_id", "http_method", "path"})
})
@Getter
@Setter
@NoArgsConstructor
public class ApiEntity {

  @Id
  @GeneratedValue(strategy = GenerationType.IDENTITY)
  @Column(name = "id", nullable = false)
  private Long id;

  @Column(name = "application_id", nullable = false)
  private Long applicationId;

  @Column(name = "operation_id", nullable = false, length = 128)
  private String operationId;

  @Enumerated(EnumType.STRING)
  @JdbcTypeCode(SqlTypes.VARCHAR)
  @Column(name = "http_method", nullable = false, length = 10)
  private RequestMethod httpMethod;

  @Column(name = "path", nullable = false, length = 512)
  private String path;
}
