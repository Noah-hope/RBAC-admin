package com.rbac.rbac1unified.config;

import com.rbac.rbac1unified.config.DataProtection;
import com.rbac.rbac1unified.entity.UserAccount;
import com.rbac.rbac1unified.entity.Role;
import com.rbac.rbac1unified.mapper.RoleMapper;
import org.springframework.core.annotation.Order;
import com.rbac.rbac1unified.mapper.UserMapper;
import lombok.RequiredArgsConstructor;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** 加密存量用户资料，保留既有账号和密码摘要。 */
@Service
@Order(5)
@RequiredArgsConstructor
public class Rbac2DataInitialization implements ApplicationRunner {
  private final UserMapper users;
  private final RoleMapper roles;
  private final AuthorizationIntegrity integrity;
  private final DataProtection protection;

  /** 只处理从旧版本升级、尚有明文姓名的行。 */
  @Override
  @Transactional
  public void run(ApplicationArguments args) {
    for (UserAccount user : users.findAll()) {
      if (user.getNameCiphertext() == null && user.getProfileMac() == null && !user.getName().isBlank()) {
        protection.protect(user, user.getName(), null);
        integrity.signUser(user);
      }
    }
    for (Role role : roles.findAll()) {
      if (role.getPermissionSetMac() == null) {
        integrity.signRole(role);
      }
    }
  }
}
