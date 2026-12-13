package com.rbac2.unified;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.rbac2.unified.infrastructure.persistence.entity.BusinessApplication;
import com.rbac2.unified.infrastructure.persistence.entity.Permission;
import com.rbac2.unified.infrastructure.persistence.entity.Role;
import com.rbac2.unified.infrastructure.persistence.entity.RolePermission;
import com.rbac2.unified.infrastructure.persistence.entity.UserAccount;
import com.rbac2.unified.infrastructure.persistence.entity.UserRole;
import com.rbac2.unified.infrastructure.persistence.mapper.ApiMapper;
import com.rbac2.unified.infrastructure.persistence.mapper.ApiPermissionMapper;
import com.rbac2.unified.infrastructure.persistence.mapper.ApplicationMapper;
import com.rbac2.unified.infrastructure.persistence.mapper.PermissionMapper;
import com.rbac2.unified.infrastructure.persistence.mapper.RoleMapper;
import com.rbac2.unified.infrastructure.persistence.mapper.RolePermissionMapper;
import com.rbac2.unified.infrastructure.persistence.mapper.UserMapper;
import com.rbac2.unified.infrastructure.persistence.mapper.UserRoleMapper;
import com.rbac2.unified.service.port.api.command.RegisterApiCommand;
import com.rbac2.unified.service.port.api.result.ApiResult;
import com.rbac2.unified.service.shared.ManagementFailure;
import com.rbac2.unified.service.shared.SessionUser;
import com.rbac2.unified.service.structured.api.StructuredApiService;
import com.rbac2.unified.service.structured.audit.StructuredOperationLogService;
import com.rbac2.unified.service.structured.auth.StructuredPermissionCheckService;
import com.rbac2.unified.service.structured.permission.StructuredRolePermissionService;
import java.util.List;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.orm.jpa.DataJpaTest;
import org.springframework.context.annotation.Import;

/**
 * API 登记与 API 鉴权的持久化测试：API 与权限多对多关联，持有任一关联权限即可调用。
 *
 * <p>用 {@code @DataJpaTest} 只加载 JPA 和相关服务，由 Hibernate 按实体建表。
 */
@DataJpaTest(
    properties = {"spring.flyway.enabled=false", "spring.jpa.hibernate.ddl-auto=create-drop"})
@Import({
  com.rbac2.unified.infrastructure.cache.AuthorizationCacheStore.class,
  org.springframework.boot.autoconfigure.jackson.JacksonAutoConfiguration.class,
  com.rbac2.unified.infrastructure.security.DataProtection.class,
  com.rbac2.unified.infrastructure.security.AuthorizationIntegrity.class,
  com.rbac2.unified.service.structured.permission.StructuredAuthorizationQueryService.class,
  com.rbac2.unified.service.structured.constraint.StructuredConstraintService.class,
  com.rbac2.unified.infrastructure.persistence.ConstraintMemberStore.class,
  com.rbac2.unified.infrastructure.persistence.JpaAuthorizationGraph.class,
  com.rbac2.unified.service.structured.department.StructuredDepartmentService.class,
  StructuredApiService.class,
  StructuredOperationLogService.class,
  com.rbac2.unified.infrastructure.audit.OperationLogReaderAdapter.class,
  com.rbac2.unified.infrastructure.audit.JpaOperationLogWriter.class,
  StructuredPermissionCheckService.class,
  StructuredRolePermissionService.class
})
class ApiPersistenceTest {

  @Autowired
  com.rbac2.unified.infrastructure.security.DataProtection protection;

  @Autowired
  com.rbac2.unified.infrastructure.security.AuthorizationIntegrity integrity;

  @Autowired
  StructuredPermissionCheckService checks;

  @Autowired
  UserMapper users;

  @Autowired
  RoleMapper roles;

  @Autowired
  RolePermissionMapper rolePermissions;

  @Autowired
  UserRoleMapper assignments;

  @Autowired
  StructuredApiService service;

  @Autowired
  ApplicationMapper apps;

  @Autowired
  PermissionMapper permissions;

  @Autowired
  ApiMapper apis;

  @Autowired
  ApiPermissionMapper links;

  /** 执行登记操作的总管理员。 */
  private final SessionUser actor = new SessionUser(1, "admin", "管理员", null, "TOTAL_ADMIN");

  @Test
  @DisplayName("RBAC0：一个 API 可被多项权限共享，解除其中一项关联仍保留 API，删除 API 时只删除关联")
  void sharedApiSurvivesUnlinkAndCanBeRemovedIndependently() {
    BusinessApplication app = new BusinessApplication();
    app.setName("课程");
    app.setCode("course");
    apps.save(app);
    Permission first = permission(app.getId(), "course:view");
    Permission second = permission(app.getId(), "course:edit");
    ApiResult api = service.create(actor, app.getId(), new RegisterApiCommand("listCourses", "GET", "/courses"));
    service.replaceLinks(app.getId(), first.getId(), List.of(api.id()));
    service.replaceLinks(app.getId(), second.getId(), List.of(api.id()));
    service.replaceLinks(app.getId(), first.getId(), List.of());
    assertThat(apis.existsById(api.id())).isTrue();
    assertThat(links.findByApiId(api.id()))
        .extracting(l -> l.getPermissionId())
        .containsExactly(second.getId());
    service.delete(actor, app.getId(), api.id());
    assertThat(links.findByApiId(api.id())).isEmpty();
    assertThat(permissions.existsById(second.getId())).isTrue();
  }

  @Test
  @DisplayName("RBAC0：不能把 API 关联到其他应用的权限")
  void crossApplicationLinksAreRejected() {
    BusinessApplication app = new BusinessApplication();
    app.setName("课程");
    app.setCode("course");
    apps.save(app);
    ApiResult api = service.create(actor, app.getId(), new RegisterApiCommand("listCourses", "GET", "/courses"));
    assertThatThrownBy(() -> service.replaceLinks(app.getId() + 1, 1, List.of(api.id())))
        .isInstanceOf(ManagementFailure.class);
  }

  @Test
  @DisplayName("RBAC0：持有任一关联权限即可调用 API，撤销角色后立即拒绝，未登记的 API 报不存在")
  void apiAllowsAnyLinkedEffectivePermissionAndDeniesAfterRevoke() {
    BusinessApplication app = new BusinessApplication();
    app.setName("课程");
    app.setCode("course");
    apps.save(app);
    Permission permission = permission(app.getId(), "course:view");
    ApiResult api = service.create(actor, app.getId(), new RegisterApiCommand("listCourses", "GET", "/courses"));
    service.replaceLinks(app.getId(), permission.getId(), List.of(api.id()));
    UserAccount user = new UserAccount();
    user.setUsername("teacher");
    user.setName("教师");
    user.setPasswordHash("hash");
    user.setStatus("ACTIVE");
    protection.protect(user, "教师", null);
    users.save(user);
    Role role = new Role();
    role.setName("教师");
    role.setDescription("");
    role.setRoleType("BUSINESS");
    roles.save(role);
    RolePermission link = new RolePermission();
    link.setRoleId(role.getId());
    link.setPermissionId(permission.getId());
    rolePermissions.save(link);
    Permission login = permission(app.getId(), Permission.LOGIN_CODE);
    login.setType(Permission.LOGIN);
    RolePermission loginGrant = new RolePermission();
    loginGrant.setRoleId(role.getId());
    loginGrant.setPermissionId(login.getId());
    rolePermissions.save(loginGrant);
    integrity.signRole(role);
    UserRole assignment = new UserRole();
    assignment.setUserId(user.getId());
    assignment.setRoleId(role.getId());
    assignments.save(assignment);
    integrity.signUser(user);
    assertThat(checks.checkApi(user.getId(), "course", "listCourses").allowed()).isTrue();
    assignments.delete(assignment);
    integrity.signUser(user);
    assignments.flush();
    assertThat(checks.checkApi(user.getId(), "course", "listCourses").allowed()).isFalse();
    assertThatThrownBy(() -> checks.checkApi(user.getId(), "course", "missing"))
        .isInstanceOf(ManagementFailure.class);
  }

  /** 在给定应用下创建菜单权限，编码同时用作名称。 */
  private Permission permission(long app, String code) {
    Permission p = new Permission();
    p.setApplicationId(app);
    p.setName(code);
    p.setCode(code);
    p.setType("MENU");
    return permissions.save(p);
  }
}
