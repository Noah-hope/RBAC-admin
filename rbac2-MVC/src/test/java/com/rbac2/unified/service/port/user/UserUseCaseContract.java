package com.rbac2.unified.service.port.user;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.rbac2.unified.infrastructure.persistence.entity.UserEntity;
import com.rbac2.unified.infrastructure.persistence.repository.ApiJpaRepository;
import com.rbac2.unified.infrastructure.persistence.repository.PermissionJpaRepository;
import com.rbac2.unified.infrastructure.persistence.repository.UserJpaRepository;
import com.rbac2.unified.service.port.auth.PermissionCheckUseCase;
import com.rbac2.unified.infrastructure.security.BCryptPasswordHasher;
import com.rbac2.unified.infrastructure.security.ProtectedData;
import com.rbac2.unified.service.port.common.CurrentIdentity;
import com.rbac2.unified.service.port.common.CurrentIdentityGateway;
import com.rbac2.unified.service.port.common.PermissionGrantResult;
import com.rbac2.unified.service.port.common.ResourceStatus;
import com.rbac2.unified.service.port.error.BusinessException;
import com.rbac2.unified.service.port.error.ErrorCode;
import com.rbac2.unified.service.port.user.command.BatchAssignRolesCommand;
import com.rbac2.unified.service.port.user.command.CreateUserCommand;
import com.rbac2.unified.service.port.user.command.UpdateUserCommand;
import com.rbac2.unified.service.port.user.query.ListUsersQuery;
import com.rbac2.unified.service.port.user.query.PreviewMyAccessQuery;
import com.rbac2.unified.service.port.user.result.AccessPreviewResult;
import com.rbac2.unified.service.port.user.result.UserResult;
import jakarta.persistence.EntityManager;
import java.util.List;
import java.util.Set;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.orm.jpa.DataJpaTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.context.bean.override.mockito.MockitoSpyBean;

/** 用户管理、授权和单项鉴权的公共验收场景。 */
@DataJpaTest(showSql = false, properties = {
    "spring.flyway.enabled=false", "spring.test.database.replace=none",
    "spring.datasource.username=sa", "spring.datasource.password=",
    "spring.jpa.hibernate.ddl-auto=create-drop",
    "rbac.aes-key=AAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAA=",
    "rbac.mac-key=AQEBAQEBAQEBAQEBAQEBAQEBAQEBAQEBAQEBAQEBAQE="
})
public abstract class UserUseCaseContract {
  @Autowired
  private PermissionCheckUseCase checks;
  @MockitoSpyBean
  private PermissionJpaRepository permissions;
  @MockitoSpyBean
  private ApiJpaRepository apis;
  @Autowired
  private UserUseCase service;
  @Autowired
  private UserJpaRepository users;
  @Autowired
  private ProtectedData protection;
  @Autowired
  private BCryptPasswordHasher passwords;
  @Autowired
  private EntityManager em;
  @Autowired
  private JdbcTemplate jdbc;
  @MockitoBean
  private CurrentIdentityGateway identity;
  private Long admin;

  @BeforeEach
  protected void prepare() {
    jdbc.update("insert into sys_department(id,name,parent_id) values (1,'根',null),(2,'系',1),(3,'组',2),(4,'其他',1)");
    UserEntity actor = new UserEntity();
    actor.setUsername("admin");
    actor.setDepartmentId(2L);
    actor.setStatus(ResourceStatus.ACTIVE);
    actor.setNameCiphertext(protection.encrypt("管理员"));
    actor.setPhoneCiphertext(protection.encrypt("100"));
    actor.setPasswordHash("x".repeat(60));
    actor.setProfileMac(new byte[32]);
    actor.setRoleSetMac(new byte[32]);
    admin = users.save(actor).getId();
    actor.setProfileMac(protection.profile(actor));
    actor.setRoleSetMac(protection.roles(admin, Set.of()));
    when(identity.currentIdentity()).thenReturn(new CurrentIdentity(admin, "permission-center"));
    for (long id = 1; id <= 4; id++) {
      jdbc.update("insert into sys_role(id,name,status,permission_set_mac) values (?,?,'ACTIVE',?)",
          id, "角色" + id, protection.permissions(id, Set.of()));
    }
    jdbc.update("insert into sys_role_inheritance(role_id,parent_role_id) values (1,2),(1,3),(2,4),(3,4)");
  }

  private Long create(String username) {
    return service.createUser(new CreateUserCommand(username, "学生", "123", 3L, "test-pass")).id();
  }

  @Test
  @DisplayName("创建、筛选和调动用户，保留直接角色，密文及签名可重新加载")
  protected void profile() {
    Long id = create("alice");
    service.replaceUserRoles(id, List.of(1L));
    em.flush();
    em.clear();
    assertThat(passwords.matches("test-pass", users.findById(id).orElseThrow().getPasswordHash())).isTrue();
    assertThat(service.listUsers(new ListUsersQuery("学生", 2L, false, null, null, 1, 10)).total()).isZero();
    assertThat(service.listUsers(new ListUsersQuery("学生", 2L, true, 1L, ResourceStatus.ACTIVE, 1, 1)).total()).isOne();
    service.updateUser(id, new UpdateUserCommand("alice2", "新名", "456", 2L));
    em.flush();
    em.clear();
    assertThat(service.getUser(id)).isEqualTo(new UserResult(id, ResourceStatus.ACTIVE, "alice2", "新名",
        "456", 2L, List.of(1L)));
    reject(ErrorCode.CONFLICT, () -> service.deleteUser(id));
    reject(ErrorCode.CONFLICT, () -> create("alice2"));
  }

  @Test
  @DisplayName("区分超出管理范围和不存在的资源")
  protected void scope() {
    Long id = create("bob");
    reject(ErrorCode.FORBIDDEN, () -> service.updateUser(id, new UpdateUserCommand("bob","学生","1",4L)));
    reject(ErrorCode.NOT_FOUND, () -> service.getUser(Long.MAX_VALUE));
    reject(ErrorCode.NOT_FOUND, () -> service.replaceUserRoles(id, List.of(99L)));
  }

  @Test
  @DisplayName("删除已解绑用户时仅注销其本人在所有应用的会话")
  protected void deletion() {
    Long id = create("student");
    service.replaceUserRoles(id, List.of(2L));
    service.replaceUserRoles(id, List.of());
    for (int i = 1; i <= 3; i++) {
      byte[] token = new byte[32];
      token[0] = (byte) i;
      jdbc.update("insert into sys_session(token_hash,user_id,application_id,expires_at) values (?,?,?,current_timestamp)",
          token, i == 3 ? admin : id, i);
    }
    service.deleteUser(id);
    em.flush();
    em.clear();
    assertThat(users.existsById(id)).isFalse();
    assertThat(jdbc.queryForList("select user_id from sys_session", Long.class)).containsExactly(admin);
  }

  @Test
  @DisplayName("跨部门批量授权遇到越界用户时不修改其他人，调动之后立即使用新范围")
  protected void transferredScope() {
    Long id = create("manager");
    when(identity.currentIdentity()).thenReturn(new CurrentIdentity(id, "permission-center"));
    reject(ErrorCode.FORBIDDEN, () -> service.batchAssignRoles(
        new BatchAssignRolesCommand(List.of(id, admin), List.of(1L), AssignmentAction.GRANT)));
    assertThat(service.getUser(id).roleIds()).isEmpty();
    reject(ErrorCode.FORBIDDEN, () -> service.getUser(admin));
    when(identity.currentIdentity()).thenReturn(new CurrentIdentity(admin, "permission-center"));
    service.updateUser(id, new UpdateUserCommand("manager", "主任", "123", 2L));
    when(identity.currentIdentity()).thenReturn(new CurrentIdentity(id, "permission-center"));
    assertThat(service.getUser(admin).id()).isEqualTo(admin);
  }

  @Test
  @DisplayName("角色关系被直接篡改时拒绝读取授权")
  protected void tamperedRoles() {
    em.flush();
    jdbc.update("insert into sys_user_role(user_id,role_id) values (?,1)", admin);
    assertThatThrownBy(() -> service.getMyAuthorization(null)).isInstanceOf(IllegalStateException.class);
  }

  @Test
  @DisplayName("BE-R5i-03/04 批量增撤仅返回直接角色发生变化的用户，重复撤销返回空列表")
  protected void batchReportsOnlyChangedUsers() {
    Long id = create("bob");
    service.replaceUserRoles(admin, List.of(1L, 2L));
    List<Long> targets = List.of(admin, id);
    BatchAssignRolesCommand grant = new BatchAssignRolesCommand(targets, List.of(1L), AssignmentAction.GRANT);
    BatchAssignRolesCommand revoke = new BatchAssignRolesCommand(targets, List.of(2L), AssignmentAction.REVOKE);

    assertThat(service.batchAssignRoles(grant).changedUserIds()).containsExactly(id);
    assertThat(service.batchAssignRoles(revoke).changedUserIds()).containsExactly(admin);
    assertThat(service.batchAssignRoles(revoke).changedUserIds()).isEmpty();
    assertThat(service.getUser(admin).roleIds()).containsExactly(1L);
    assertThat(service.getUser(id).roleIds()).containsExactly(1L);
  }

  @Test
  @DisplayName("按整批最终状态计算继承基数，禁用后释放名额，重新启用时重验")
  protected void batch() {
    Long id = create("bob");
    jdbc.update("insert into sys_constraint_rule(id,name,kind,target_type,max_count,status) values (1,'限额','CARDINALITY','UR',1,'ACTIVE')");
    jdbc.update("insert into sys_constraint_member(rule_id,member_id,member_kind) values (1,4,'MEMBER')");
    BatchAssignRolesCommand grant = new BatchAssignRolesCommand(List.of(admin, id), List.of(1L), AssignmentAction.GRANT);
    reject(ErrorCode.CONSTRAINT_VIOLATION, () -> service.batchAssignRoles(grant));
    assertThat(service.getUser(id).roleIds()).isEmpty();
    assertThat(service.getUser(admin).roleIds()).isEmpty();
    service.changeUserStatus(id, ResourceStatus.DISABLED);
    assertThat(service.batchAssignRoles(grant).changedUserIds()).containsExactly(admin, id);
    assertThat(service.batchAssignRoles(grant).changedUserIds()).isEmpty();
    reject(ErrorCode.CONSTRAINT_VIOLATION, () -> service.changeUserStatus(id, ResourceStatus.ACTIVE));
    service.batchAssignRoles(new BatchAssignRolesCommand(List.of(admin), List.of(1L), AssignmentAction.REVOKE));
    service.changeUserStatus(id, ResourceStatus.ACTIVE);
  }

  @Test
  @DisplayName("互斥和共现均检查继承后的角色集合")
  protected void constraints() {
    jdbc.update("insert into sys_constraint_rule(id,name,kind,target_type,status) values (1,'互斥','MUTEX','UR','ACTIVE'),(2,'共现','COOCCURRENCE','UR','ACTIVE')");
    jdbc.update("insert into sys_constraint_member(rule_id,member_id,member_kind) values (1,2,'MEMBER'),(1,3,'MEMBER'),(2,3,'DEPENDENT'),(2,2,'REQUIRED')");
    reject(ErrorCode.CONSTRAINT_VIOLATION, () -> service.replaceUserRoles(admin, List.of(1L)));
    reject(ErrorCode.CONSTRAINT_VIOLATION, () -> service.replaceUserRoles(admin, List.of(3L)));
  }

  @Test
  @DisplayName("BE-R5l-13 预览时独立计算登录资格和接口权限，缺少登录权限仍列出已授权接口")
  protected void previewWithoutLoginPermission() {
    prepareAccess();
    AccessPreviewResult preview = service.previewMyAccess(new PreviewMyAccessQuery("permission-center", null));
    assertThat(preview.loginAllowed()).isFalse();
    assertThat(preview.operationIds()).containsExactly("edit");
    assertThat(service.previewMyAccess(new PreviewMyAccessQuery("permission-center", "edit"))).isEqualTo(preview);
    assertThat(service.previewMyAccess(new PreviewMyAccessQuery("other", "edit")).operationIds()).isEmpty();
  }

  @Test
  @DisplayName("本人权限按项去重，保留菱形继承路径，预览限制在目标应用")
  protected void sources() {
    jdbc.update("insert into sys_application(id,name,code,status) values (1,'课程','course','ACTIVE')");
    jdbc.update("insert into sys_permission(id,name,code,type,status,application_id) values (1,'登录','application:login','BUTTON','ACTIVE',1)");
    jdbc.update("insert into sys_api(id,application_id,operation_id,http_method,path) values (1,1,'read','GET','/read')");
    jdbc.update("insert into sys_api_permission(api_id,permission_id) values (1,1)");
    jdbc.update("insert into sys_role_permission(role_id,permission_id) values (4,1)");
    jdbc.update("update sys_role set permission_set_mac=? where id=4", protection.permissions(4L, Set.of(1L)));
    service.replaceUserRoles(admin, List.of(1L));
    List<PermissionGrantResult> permissions = service.getMyAuthorization(null).permissions();
    assertThat(permissions).hasSize(1);
    assertThat(permissions.getFirst().sources()).hasSize(2);
    AccessPreviewResult preview = service.previewMyAccess(new PreviewMyAccessQuery("course", null));
    assertThat(preview.loginAllowed()).isTrue();
    assertThat(preview.operationIds()).containsExactly("read");
    assertThat(service.previewMyAccess(new PreviewMyAccessQuery("course", "other")).operationIds()).isEmpty();
    em.flush();
    em.clear();
    jdbc.update("update sys_role set status='DISABLED' where id=2");
    assertThat(service.getMyAuthorization(null).permissions().getFirst().sources())
        .extracting(source -> source.rolePath()).containsExactly(List.of(1L, 3L, 4L));
    em.flush();
    em.clear();
    jdbc.update("update sys_role set status='DISABLED' where id=4");
    assertThat(service.getMyAuthorization(null).permissions()).isEmpty();
    assertThat(service.getUserAuthorization(admin, 1L).permissions().getFirst().effective()).isFalse();
  }

  @Test
  @DisplayName("同一权限保留直接和继承的所有有效来源，全部失效后管理端仍可查看配置路径")
  protected void directAndInheritedSources() {
    jdbc.update("insert into sys_application(id,name,code,status) values (1,'课程','course','ACTIVE')");
    jdbc.update("insert into sys_permission(id,name,code,type,status,application_id) values (1,'查看','view','MENU','ACTIVE',1)");
    jdbc.update("insert into sys_role_permission(role_id,permission_id) values (1,1),(4,1)");
    for (Long roleId : List.of(1L, 4L)) {
      jdbc.update("update sys_role set permission_set_mac=? where id=?", protection.permissions(roleId, Set.of(1L)), roleId);
    }
    service.replaceUserRoles(admin, List.of(1L));
    List<List<Long>> paths = List.of(List.of(1L), List.of(1L, 2L, 4L), List.of(1L, 3L, 4L));
    assertThat(service.getMyAuthorization(1L).permissions()).singleElement().satisfies(permission ->
        assertThat(permission.sources()).extracting(PermissionGrantResult.Source::rolePath)
            .containsExactlyInAnyOrderElementsOf(paths));
    em.flush();
    em.clear();
    jdbc.update("update sys_role set status='DISABLED' where id=1");
    assertThat(service.getMyAuthorization(1L).permissions()).isEmpty();
    assertThat(service.getUserAuthorization(admin, 1L).permissions()).singleElement().satisfies(permission -> {
      assertThat(permission.effective()).isFalse();
      assertThat(permission.sources()).extracting(PermissionGrantResult.Source::rolePath)
          .containsExactlyInAnyOrderElementsOf(paths);
    });
  }

  @Test
  @DisplayName("停用账号保留配置路径和角色来源，重新启用后恢复有效授权")
  protected void disabledUserSources() {
    prepareAccess();
    Long id = create("teacher");
    service.replaceUserRoles(id, List.of(1L, 2L));
    service.changeUserStatus(id, ResourceStatus.DISABLED);
    assertThat(service.getUserAuthorization(id, 1L).roles()).allMatch(role -> !role.effective());
    assertThat(service.getUserAuthorization(id, 1L).permissions())
        .filteredOn(permission -> permission.code().equals("course:edit")).singleElement().satisfies(permission -> {
          assertThat(permission.effective()).isFalse();
          assertThat(permission.sources()).extracting(PermissionGrantResult.Source::rolePath)
              .containsExactlyInAnyOrder(List.of(1L, 2L), List.of(2L));
        });
    service.changeUserStatus(id, ResourceStatus.ACTIVE);
    assertThat(service.getUserAuthorization(id, 1L).roles()).filteredOn(role -> role.roleId().equals(2L))
        .singleElement().satisfies(role -> {
          assertThat(role.direct()).isTrue();
          assertThat(role.inheritedEffective()).isTrue();
        });
    assertThat(service.getUserAuthorization(id, 1L).permissions())
        .filteredOn(permission -> permission.code().equals("course:edit")).singleElement().satisfies(permission -> {
          assertThat(permission.effective()).isTrue();
          assertThat(permission.sources()).extracting(PermissionGrantResult.Source::rolePath)
              .containsExactly(List.of(1L, 2L));
        });
  }

  @Test
  @DisplayName("当前身份包含有效的直接与继承角色，权限只取会话所属应用且不重复")
  protected void currentIdentityPermissions() {
    prepareAccess();
    service.replaceUserRoles(admin, List.of(1L, 3L));
    assertThat(checks.getIdentityCurrentUser()).satisfies(result -> {
      assertThat(result.roles()).containsExactlyInAnyOrder("角色1", "角色2", "角色3", "角色4");
      assertThat(result.permissions()).containsExactlyInAnyOrder("course:view", "course:edit");
    });
    when(identity.currentIdentity()).thenReturn(new CurrentIdentity(admin, "other"));
    assertThat(checks.getIdentityCurrentUser().permissions()).isEmpty();
  }

  @Test
  @DisplayName("单项鉴权只查询目标应用的权限和 API，多个关联权限满足其一即可")
  protected void targetedChecks() {
    prepareAccess();
    assertThat(checks.checkIdentityPermission("course:edit")).isTrue();
    assertThat(checks.checkIdentityPermission("course:delete")).isFalse();
    assertThat(checks.getApiAuthority("edit")).isTrue();
    assertThat(checks.getApiAuthority("missing")).isFalse();
    verify(permissions, never()).findAll();
    verify(apis, never()).findAllById(any());
    verify(permissions).findByApplicationIdAndCode(1L, "course:edit");
    verify(apis).findByApplicationIdAndOperationId(1L, "edit");
    when(identity.currentIdentity()).thenReturn(new CurrentIdentity(admin, "other"));
    assertThat(checks.getApiAuthority("edit")).isFalse();
    assertThat(checks.checkIdentityPermission("course:edit")).isFalse();
  }

  @Test
  @DisplayName("同一直接角色可通过不同父角色获得菜单和按钮，不能跨直接角色拼接")
  protected void menuScope() {
    prepareAccess();
    service.replaceUserRoles(admin, List.of(2L, 3L));
    assertThat(checks.getApiAuthority("edit")).isFalse();
    assertThat(checks.checkIdentityPermission("course:edit")).isFalse();
    service.replaceUserRoles(admin, List.of(1L));
    assertThat(checks.getApiAuthority("edit")).isTrue();
    em.flush();
    em.clear();
    jdbc.update("update sys_permission set status='DISABLED' where id=1");
    assertThat(checks.checkIdentityPermission("course:edit")).isFalse();
    assertThat(checks.getApiAuthority("edit")).isFalse();
  }

  @Test
  @DisplayName("停用父角色、权限或目标应用后，单项鉴权与完整授权查询保持一致")
  protected void inactiveGrants() {
    prepareAccess();
    jdbc.update("update sys_role set status='DISABLED' where id=2");
    checkDenied();
    em.clear();
    jdbc.update("update sys_role set status='ACTIVE' where id=2");
    jdbc.update("update sys_permission set status='DISABLED' where id=2");
    checkDenied();
    em.clear();
    jdbc.update("update sys_permission set status='ACTIVE' where id=2");
    jdbc.update("update sys_application set status='DISABLED' where id=1");
    checkDenied();
  }

  private void checkDenied() {
    assertThat(checks.checkIdentityPermission("course:edit")).isFalse();
    assertThat(checks.getApiAuthority("edit")).isFalse();
    assertThat(checks.listApiAuthorities()).doesNotContain("edit");
  }

  @Test
  @DisplayName("用户角色集合签名不匹配时拒绝单项鉴权")
  protected void verifyUserRoleSet() {
    prepareAccess();
    jdbc.update("insert into sys_user_role(user_id,role_id) values (?,2)", admin);
    assertThatThrownBy(() -> checks.getApiAuthority("edit")).isInstanceOf(IllegalStateException.class);
    assertThatThrownBy(() -> checks.checkIdentityPermission("course:edit")).isInstanceOf(IllegalStateException.class);
  }

  @Test
  @DisplayName("单项鉴权仍校验角色的完整权限集合签名")
  protected void verifyFullRoleSet() {
    prepareAccess();
    jdbc.update("insert into sys_role_permission(role_id,permission_id) values (2,3)");
    assertThatThrownBy(() -> checks.getApiAuthority("edit")).isInstanceOf(IllegalStateException.class);
    assertThatThrownBy(() -> checks.checkIdentityPermission("course:edit")).isInstanceOf(IllegalStateException.class);
  }

  private void prepareAccess() {
    jdbc.update("insert into sys_application(id,name,code,status) values (1,'权限','permission-center','ACTIVE'),(2,'其他','other','ACTIVE')");
    jdbc.update("""
        insert into sys_permission(id,name,code,type,status,application_id,parent_id) values
        (1,'课程','course:view','MENU','ACTIVE',1,null),
        (2,'编辑','course:edit','BUTTON','ACTIVE',1,1),
        (3,'删除','course:delete','BUTTON','ACTIVE',1,null),
        (4,'编辑','course:edit','BUTTON','ACTIVE',2,null)
        """);
    jdbc.update("insert into sys_api(id,application_id,operation_id,http_method,path) values (1,1,'edit','PUT','/edit'),(2,2,'edit','PUT','/edit')");
    jdbc.update("insert into sys_api_permission(api_id,permission_id) values (1,3),(1,2),(2,4)");
    jdbc.update("insert into sys_role_permission(role_id,permission_id) values (2,2),(3,1)");
    jdbc.update("update sys_role set permission_set_mac=? where id=2", protection.permissions(2L, Set.of(2L)));
    jdbc.update("update sys_role set permission_set_mac=? where id=3", protection.permissions(3L, Set.of(1L)));
    service.replaceUserRoles(admin, List.of(1L));
    em.flush();
    em.clear();
  }

  private void reject(ErrorCode code, Runnable action) {
    assertThatThrownBy(action::run).isInstanceOfSatisfying(BusinessException.class,
        error -> assertThat(error.errorCode()).isEqualTo(code));
  }
}
