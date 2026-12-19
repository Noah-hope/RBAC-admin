package com.rbac2.webflux.infrastructure.persistence.entity;

import com.rbac2.webflux.service.port.common.ResourceStatus;
import org.springframework.data.annotation.Id;
import org.springframework.data.relational.core.mapping.Table;

/** 用户及资料和角色集合签名的只读映射。 */
@Table("sys_user")
public record UserEntity(
    @Id
    Long id,
    Long departmentId,
    String username,
    String passwordHash,
    byte[] nameCiphertext,
    byte[] phoneCiphertext,
    ResourceStatus status,
    byte[] profileMac,
    byte[] roleSetMac) {
  /** 避免输出账号、密码散列和会话数据。 */
  @Override
  public String toString() {
    return "UserEntity[已隐藏]";
  }
}
