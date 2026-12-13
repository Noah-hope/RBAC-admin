package com.rbac2.unified.acceptance.support;

import com.rbac2.unified.infrastructure.persistence.entity.UserAccount;
import com.rbac2.unified.infrastructure.security.DataProtection;
import java.util.List;
import org.springframework.jdbc.core.JdbcTemplate;

/** 为直接写库的旧验收夹具生成与正常数据相同的签名。 */
public final class ProtectedFixtures {
  private final JdbcTemplate jdbc;
  private final DataProtection protection;

  public ProtectedFixtures(JdbcTemplate jdbc, DataProtection protection) {
    this.jdbc = jdbc;
    this.protection = protection;
  }

  /** 加密新建夹具并按当前用户名、状态、密码和角色关联签名。 */
  public void signUser(long id) {
    UserAccount account = jdbc.queryForObject(
        "select * from sys_user where id=?", (row, index) -> {
          UserAccount user = new UserAccount();
          user.setId(id);
          user.setUsername(row.getString("username"));
          user.setDepartmentId(row.getObject("department_id", Long.class));
          user.setName(row.getString("name"));
          user.setStatus(row.getString("status"));
          user.setPasswordHash(row.getString("password_hash"));
          user.setNameCiphertext(row.getBytes("name_ciphertext"));
          user.setPhoneCiphertext(row.getBytes("phone_ciphertext"));
          return user;
        }, id);
    if (account.getNameCiphertext() == null) {
      protection.protect(account, account.getName(), null);
    } else {
      protection.signProfile(account);
    }
    jdbc.update("update sys_user set name=?, name_ciphertext=?, profile_mac=?, role_set_mac=? where id=?",
        account.getName(), account.getNameCiphertext(), account.getProfileMac(),
        protection.relationMac("user-roles", id, jdbc.queryForList(
            "select role_id from sys_user_role where user_id=?", Long.class, id)), id);
  }

  /** 签名角色夹具已配置的直接权限。 */
  public void signRole(long id) {
    List<Long> ids = jdbc.queryForList("select permission_id from sys_role_permission where role_id=?", Long.class, id);
    jdbc.update("update sys_role set permission_set_mac=? where id=?",
        protection.relationMac("role-permissions", id, ids), id);
  }

  /** 仿照正式应用登记创建固定登录权限。 */
  public void registerLogin(long applicationId) {
    jdbc.update("insert into sys_permission(application_id,name,code,type) values (?, '登录应用','application:login','LOGIN')",
        applicationId);
  }

  /** 读取应用已有的登录权限。 */
  public long loginPermission(String applicationCode) {
    return jdbc.queryForObject(
        "select p.id from sys_permission p join sys_application a on p.application_id=a.id "
            + "where p.code='application:login' and a.code=?", Long.class, applicationCode);
  }

  /** 向夹具角色加入所需登录权，然后签名。 */
  public void grantLogin(long role, String applicationCode) {
    long permission = loginPermission(applicationCode);
    if (jdbc.queryForObject("select count(*) from sys_role_permission where role_id=? and permission_id=?",
        Long.class, role, permission) == 0) {
      jdbc.update("insert into sys_role_permission(role_id, permission_id) values (?, ?)", role, permission);
      signRole(role);
    }
  }
}
