package com.rbac2.unified.infrastructure.persistence;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.rbac2.unified.infrastructure.security.ProtectedData;
import com.rbac2.unified.service.ddd.domain.model.*;
import com.rbac2.unified.service.ddd.domain.repository.*;
import com.rbac2.unified.service.port.common.RequestMethod;
import com.rbac2.unified.service.port.constraint.TargetType;
import com.rbac2.unified.service.port.permission.PermissionType;
import jakarta.persistence.EntityManager;
import java.time.Instant;
import java.util.List;
import java.util.Set;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.orm.jpa.DataJpaTest;
import org.springframework.context.annotation.ComponentScan;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.JdbcTemplate;

/** 两种领域实现读写同一组实体。 */
@DataJpaTest(showSql = false, properties = {
    "spring.flyway.enabled=false",
    "spring.test.database.replace=none",
    "spring.datasource.url=jdbc:h2:mem:aggregates;MODE=MySQL",
    "spring.datasource.username=sa",
    "spring.datasource.password=",
    "spring.jpa.hibernate.ddl-auto=create-drop",
    "rbac.aes-key=AAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAA=",
    "rbac.mac-key=AQEBAQEBAQEBAQEBAQEBAQEBAQEBAQEBAQEBAQEBAQE="
})
@ComponentScan({"com.rbac2.unified.infrastructure.persistence.adapter.ddd", "com.rbac2.unified.infrastructure.persistence.adapter.fullpower"})
@Import(ProtectedData.class)
class AggregateAdapterTest {
  @Autowired
  private EntityManager em;
  @Autowired
  private JdbcTemplate sql;
  @Autowired
  private UserRepository users;
  @Autowired
  private RoleRepository roles;
  @Autowired
  private com.rbac2.unified.service.fullpower.domain.repository.UserRepository fullUsers;
  @Autowired
  private com.rbac2.unified.service.fullpower.domain.repository.RoleRepository fullRoles;

  private User account() {
    User draft = User.create("alice", "姓名", "13000000000", "x".repeat(60), 1L);
    draft.replaceRoles(Set.of(9L, 7L));
    User saved = users.save(draft);
    em.flush();
    em.clear();
    return saved;
  }

  @Test
  @DisplayName("跨实现读取密文与直接角色，变更后校验两组签名")
  void encrypted() {
    Long id = account().getId();
    com.rbac2.unified.service.fullpower.domain.model.User user = fullUsers.findById(id).orElseThrow();
    assertThat(user.getPhone()).isEqualTo("13000000000");
    user.revokeRoles(Set.of(7L));
    user.updateProfile("alice", "新姓名", "13111111111");
    fullUsers.save(user);
    em.flush();
    em.clear();
    assertThat(users.findByUsername("alice").orElseThrow().getRoleIds()).containsExactly(9L);
    em.clear();
    sql.update("update sys_user set username='changed' where id=?", id);
    assertThatThrownBy(() -> users.findById(id)).hasMessageContaining("完整性");
  }

  @Test
  @DisplayName("检测用户角色关联被移除")
  void userRoles() {
    Long id = account().getId();
    sql.update("delete from sys_user_role where user_id=?", id);
    assertThatThrownBy(() -> fullUsers.findById(id)).hasMessageContaining("完整性");
  }

  @Test
  @DisplayName("检测角色直接权限被改动")
  void rolePermissions() {
    Role role = roles.save(Role.create("测试", null));
    em.flush();
    em.clear();
    assertThat(fullRoles.findAll()).hasSize(1);
    sql.update("insert into sys_role_permission (role_id, permission_id) values (?,?)", role.getId(), 12L);
    assertThatThrownBy(() -> fullRoles.findById(role.getId())).hasMessageContaining("完整性");
    assertThatThrownBy(() -> roles.findById(role.getId())).hasMessageContaining("完整性");
  }

  @Test
  @DisplayName("部门、应用、菜单、接口、规则与会话按聚合往返")
  void aggregates(@Autowired DepartmentRepository departments,
      @Autowired BusinessApplicationRepository applications, @Autowired PermissionRepository permissions,
      @Autowired ApiRepository apis, @Autowired AuthorizationRuleRepository rules,
      @Autowired LoginSessionRepository sessions) {
    Department root = departments.save(Department.restore(null, "根", null));
    departments.save(Department.create("系", root.getId(), new DepartmentTree(List.of(root))));
    BusinessApplication app = applications.save(BusinessApplication.register("test", "测试"));
    Permission p = permissions.save(Permission.create(app.getId(), "菜单", "test:view", PermissionType.MENU, null));
    Api api = Api.register(app.getId(), "view", RequestMethod.GET, "/view");
    api.configurePermissions(Set.of(p.getId()), new PermissionCatalog(List.of(p), Set.of(app.getId())));
    apis.save(api);
    rules.save(AuthorizationRule.requires("依赖", TargetType.RP, 1L, Set.of(2L, 3L)));
    sessions.save(LoginSession.restore(new byte[32], 1L, app.getId(), Instant.now().plusSeconds(60)));
    em.flush();
    em.clear();
    assertThat(departments.findAll()).hasSize(2);
    assertThat(apis.findAll().getFirst().allows(app.getId(), Set.of(p.getId()))).isTrue();
    assertThat(rules.findAll().getFirst().getMembers()).hasSize(3);
    assertThat(sessions.findByTokenHash(new byte[32])).isPresent();
  }
}
