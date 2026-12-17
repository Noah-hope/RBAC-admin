package com.rbac2.unified.service.port.common;

/** 密码单向哈希与校验端口，底层由基础设施层基于 BCrypt 实现。 */
public interface PasswordHasher {

  String hash(String rawPassword);

  boolean matches(String rawPassword, String passwordHash);
}
