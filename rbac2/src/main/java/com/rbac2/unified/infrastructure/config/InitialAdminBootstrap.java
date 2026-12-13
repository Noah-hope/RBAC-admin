package com.rbac2.unified.infrastructure.config;

import com.rbac2.unified.infrastructure.persistence.entity.Role;
import com.rbac2.unified.infrastructure.persistence.entity.UserAccount;
import com.rbac2.unified.infrastructure.persistence.entity.UserRole;
import com.rbac2.unified.infrastructure.persistence.mapper.RoleMapper;
import com.rbac2.unified.infrastructure.persistence.mapper.UserMapper;
import com.rbac2.unified.infrastructure.persistence.mapper.UserRoleMapper;
import com.rbac2.unified.infrastructure.security.AuthorizationIntegrity;
import com.rbac2.unified.infrastructure.security.DataProtection;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.context.annotation.Profile;
import org.springframework.core.annotation.Order;
import com.rbac2.unified.service.port.auth.gateway.PasswordHasher;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * 首次启动初始化：系统中还没有总管理员时，用配置的账号和密码创建总管理员。
 *
 * <p>已有总管理员时什么也不做，因此重复启动不会覆盖已修改的密码。
 */
@Service
@Profile({"structured", "fullpower & !ddd"})
@Order(10)
public class InitialAdminBootstrap implements ApplicationRunner {

  private final RoleMapper roles;

  private final UserMapper users;

  private final UserRoleMapper userRoles;

  private final PasswordHasher passwords;
  private final DataProtection protection;
  private final AuthorizationIntegrity integrity;

  private final String username;

  private final String password;

  /**
   * 注入依赖和初始化账号配置。
   *
   * @param roles 角色 Mapper
   * @param users 用户 Mapper
   * @param userRoles 用户角色关联 Mapper
   * @param passwords 密码编码器，保存 Argon2 摘要
   * @param username 初始总管理员账号，来自 rbac.bootstrap.username
   * @param password 初始总管理员密码，来自 rbac.bootstrap.password
   */
  public InitialAdminBootstrap(
      RoleMapper roles,
      UserMapper users,
      UserRoleMapper userRoles,
      PasswordHasher passwords,
      DataProtection protection,
      AuthorizationIntegrity integrity,
      @Value("${rbac.bootstrap.username}")
      String username,
      @Value("${rbac.bootstrap.password}")
      String password) {
    this.roles = roles;
    this.users = users;
    this.userRoles = userRoles;
    this.passwords = passwords;
    this.protection = protection;
    this.integrity = integrity;
    this.username = username;
    this.password = password;
  }

  /**
   * 应用启动后检查并创建总管理员。
   *
   * @param args 启动参数，未使用
   * @throws IllegalStateException 需要创建总管理员但配置的账号或密码无效时阻止启动
   */
  @Override
  @Transactional
  public void run(ApplicationArguments args) {
    Role role = roles.findByRoleType(Role.TOTAL_ADMIN);
    if (userRoles.existsByRoleId(role.getId())) {
      return;
    }
    if (username.isBlank() || username.length() > 32 || password.isBlank()) {
      throw new IllegalStateException(
          "Set RBAC1_ADMIN_PASSWORD and a valid RBAC1_ADMIN_USERNAME for first startup");
    }
    UserAccount admin = new UserAccount();
    admin.setUsername(username);

    admin.setPasswordHash(passwords.hash(password));
    admin.setStatus(UserAccount.ACTIVE);
    protection.protect(admin, "总管理员", null);
    users.save(admin);

    UserRole assignment = new UserRole();
    assignment.setUserId(admin.getId());
    assignment.setRoleId(role.getId());
    userRoles.save(assignment);
    integrity.signUser(admin);
  }
}
