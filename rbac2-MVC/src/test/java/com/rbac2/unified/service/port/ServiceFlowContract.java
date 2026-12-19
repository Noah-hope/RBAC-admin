package com.rbac2.unified.service.port;

import com.rbac2.unified.api.auth.PermissionCheckController;
import com.rbac2.unified.infrastructure.config.InitialAdministrator;
import com.rbac2.unified.infrastructure.persistence.adapter.ddd.JpaRoleRepositoryAdapter;
import com.rbac2.unified.infrastructure.persistence.adapter.ddd.JpaUserRepositoryAdapter;
import com.rbac2.unified.infrastructure.persistence.entity.ConstraintMemberEntity.MemberKind;
import com.rbac2.unified.infrastructure.persistence.repository.ApplicationJpaRepository;
import com.rbac2.unified.infrastructure.persistence.repository.ConstraintMemberJpaRepository;
import com.rbac2.unified.infrastructure.persistence.repository.ConstraintRuleJpaRepository;
import com.rbac2.unified.infrastructure.persistence.repository.DepartmentJpaRepository;
import com.rbac2.unified.infrastructure.persistence.repository.PermissionJpaRepository;
import com.rbac2.unified.infrastructure.persistence.repository.SessionJpaRepository;
import com.rbac2.unified.infrastructure.persistence.repository.UserJpaRepository;
import com.rbac2.unified.infrastructure.security.SessionAuthentication;
import com.rbac2.unified.service.port.api.ApiUseCase;
import com.rbac2.unified.service.port.api.command.ConfigureApiCommand;
import com.rbac2.unified.service.port.api.result.ApiResult;
import com.rbac2.unified.service.port.app.ApplicationUseCase;
import com.rbac2.unified.service.port.app.command.CreateApplicationCommand;
import com.rbac2.unified.service.port.app.result.ApplicationResult;
import com.rbac2.unified.service.port.auth.IdentityDirectoryUseCase;
import com.rbac2.unified.service.port.auth.PermissionCheckUseCase;
import com.rbac2.unified.service.port.auth.SessionUseCase;
import com.rbac2.unified.service.port.auth.TokenService;
import com.rbac2.unified.service.port.auth.command.LoginCommand;
import com.rbac2.unified.service.port.auth.query.ListIdentityDepartmentsQuery;
import com.rbac2.unified.service.port.auth.query.ListIdentityDepartmentUsersQuery;
import com.rbac2.unified.service.port.common.PasswordHasher;
import com.rbac2.unified.service.port.common.RequestMethod;
import com.rbac2.unified.service.port.common.ResourceStatus;
import com.rbac2.unified.service.port.constraint.ConstraintUseCase;
import com.rbac2.unified.service.port.constraint.RuleSpec;
import com.rbac2.unified.service.port.constraint.TargetType;
import com.rbac2.unified.service.port.constraint.command.ConfigureConstraintCommand;
import com.rbac2.unified.service.port.constraint.query.ListConstraintsQuery;
import com.rbac2.unified.service.port.constraint.result.ConstraintResult;
import com.rbac2.unified.service.port.constraint.result.ConstraintResult.Holder;
import com.rbac2.unified.service.port.constraint.result.ConstraintResult.Usage;
import com.rbac2.unified.service.port.department.DepartmentUseCase;
import com.rbac2.unified.service.port.department.command.ConfigureDepartmentCommand;
import com.rbac2.unified.service.port.department.result.DepartmentResult;
import com.rbac2.unified.service.port.error.BusinessException;
import com.rbac2.unified.service.port.error.ErrorCode;
import com.rbac2.unified.service.port.permission.PermissionType;
import com.rbac2.unified.service.port.permission.PermissionUseCase;
import com.rbac2.unified.service.port.permission.command.ConfigurePermissionCommand;
import com.rbac2.unified.service.port.permission.result.PermissionResult;
import com.rbac2.unified.service.port.role.RoleUseCase;
import com.rbac2.unified.service.port.role.command.ConfigureRoleCommand;
import com.rbac2.unified.service.port.role.query.ListRolesQuery;
import com.rbac2.unified.service.port.role.result.RoleResult;
import com.rbac2.unified.service.port.user.UserUseCase;
import com.rbac2.unified.service.port.user.command.CreateUserCommand;
import com.rbac2.unified.service.port.user.result.UserResult;
import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.cache.concurrent.ConcurrentMapCache;
import org.springframework.data.mongodb.core.MongoTemplate;
import org.springframework.data.redis.cache.RedisCacheManager;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.ValueOperations;
import org.springframework.mock.env.MockEnvironment;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.context.jdbc.Sql;
import org.springframework.test.context.jdbc.SqlConfig;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.web.context.request.RequestContextHolder;
import org.springframework.web.context.request.ServletRequestAttributes;
import org.springframework.web.method.HandlerMethod;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** 各实现用同一条业务流程检查真实装配、授权和回滚结果。 */
@AutoConfigureMockMvc
@SpringBootTest(properties = {
    "spring.datasource.username=sa", "spring.datasource.password=",
    "spring.flyway.enabled=false", "spring.jpa.hibernate.ddl-auto=create-drop",
    "spring.autoconfigure.exclude=org.springframework.boot.autoconfigure.mongo.MongoAutoConfiguration,"
        + "org.springframework.boot.autoconfigure.data.mongo.MongoDataAutoConfiguration",
    "rbac.aes-key=AAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAA=",
    "rbac.mac-key=AQEBAQEBAQEBAQEBAQEBAQEBAQEBAQEBAQEBAQEBAQE=",
    "rbac.jwt-key=AgICAgICAgICAgICAgICAgICAgICAgICAgICAgICAgI="
})
public abstract class ServiceFlowContract {
  @Autowired
  private MockMvc mvc;
  @Autowired
  private DepartmentJpaRepository departments;
  @Autowired
  private ApplicationJpaRepository apps;
  @Autowired
  private PermissionJpaRepository permissions;
  @Autowired
  private JpaRoleRepositoryAdapter roles;
  @Autowired
  private JpaUserRepositoryAdapter users;
  @Autowired
  private PasswordHasher passwords;
  @Autowired
  private UserJpaRepository accounts;
  @Autowired
  private SessionUseCase sessions;
  @Autowired
  private PermissionCheckUseCase checks;
  @Autowired
  private IdentityDirectoryUseCase directory;
  @Autowired
  private ApplicationUseCase applications;
  @Autowired
  private PermissionUseCase catalog;
  @Autowired
  private ApiUseCase apis;
  @Autowired
  private RoleUseCase roleService;
  @Autowired
  private ConstraintUseCase constraints;
  @Autowired
  private UserUseCase userService;
  @Autowired
  private DepartmentUseCase organization;
  @Autowired
  private SessionAuthentication authentication;
  @Autowired
  private PermissionCheckController controller;
  @Autowired
  private SessionJpaRepository sessionRecords;
  @Autowired
  private TokenService tokens;
  @Autowired
  private ConstraintMemberJpaRepository constraintMembers;
  @Autowired
  private ConstraintRuleJpaRepository constraintRules;
  @MockitoBean
  private StringRedisTemplate redis;
  @MockitoBean
  private RedisCacheManager caches;
  @MockitoBean
  private MongoTemplate mongo;

  @Test
  @DisplayName("真实用例贯通登录、资源登记、角色继承、约束回滚、目录查询与注销")
  @Sql(scripts = "/db/migration/V2__permission_center.sql",
      config = @SqlConfig(commentPrefixes = {"--", "START TRANSACTION", "COMMIT"}))
  protected void flow() throws Exception {
    when(redis.opsForValue()).thenReturn(org.mockito.Mockito.mock(ValueOperations.class));
    when(caches.getCache("rbac:auth")).thenReturn(new ConcurrentMapCache("auth"));
    when(caches.getCache("rbac:session")).thenReturn(new ConcurrentMapCache("session"));
    MockEnvironment env = new MockEnvironment()
        .withProperty("RBAC_ADMIN_PHONE", "123").withProperty("RBAC_ADMIN_PASSWORD", "test-only");
    new InitialAdministrator(env, departments, apps, permissions, roles, users, passwords, accounts).run(null);
    LoginCommand adminLogin = new LoginCommand("admin", "test-only", "permission-center");
    assertThatThrownBy(() -> sessions.login(new LoginCommand("admin", "wrong", "missing")))
        .isInstanceOfSatisfying(BusinessException.class,
            e -> assertThat(e.errorCode()).isEqualTo(ErrorCode.UNAUTHENTICATED));
    assertThatThrownBy(() -> sessions.login(new LoginCommand("admin", "test-only", "missing")))
        .isInstanceOfSatisfying(BusinessException.class, e -> assertThat(e.errorCode()).isEqualTo(ErrorCode.FORBIDDEN));
    String token = sessions.login(adminLogin).accessToken();
    try {
      selectSession(authentication, controller, token);
      assertThat(checks.getIdentityCurrentUser().no()).isEqualTo("admin");
      assertThat(checks.checkIdentityPermission("application:login")).isTrue();
      assertThat(checks.listApiAuthorities()).contains("listDepartments");
      assertThat(directory.listIdentityDepartments(new ListIdentityDepartmentsQuery(null, null, 1, 10)).total()).isOne();
      ApplicationResult app = applications.createApplication(new CreateApplicationCommand("课程", "course"));
      assertThat(applications.listApplications()).contains(app);
      assertThat(applications.updateApplication(app.id(), "课程系统").code()).isEqualTo(app.code());
      assertThat(catalog.listPermissions(app.id())).isEmpty();
      verifyApplicationStatus(applications, app.id());
      PermissionResult button = catalog.createPermission(app.id(),
          new ConfigurePermissionCommand("登录", "application:login", PermissionType.BUTTON, null, List.of()));
      ApiResult api = apis.createApi(app.id(),
          new ConfigureApiCommand("read", RequestMethod.GET, "/read", List.of(button.id())));
      verifyMenuChanges(catalog, roleService, constraints, app.id(), api.id());
      RoleResult role = roleService.createRole(new ConfigureRoleCommand("甲", null, List.of(), List.of(button.id())));
      RoleResult child = roleService.createRole(new ConfigureRoleCommand("乙", null, List.of(role.id()), List.of()));
      expectDeleteConflict(() -> roleService.deleteRole(role.id()));
      expectDeleteConflict(() -> roleService.deleteRole(child.id()));
      verifyUniqueRoleName(roleService, role, child);
      assertThat(roleService.listRoles(new ListRolesQuery("更新描述", ResourceStatus.ACTIVE, 1, 10)).items())
          .extracting(RoleResult::id).containsExactly(child.id());
      assertThat(roleService.getRoleAuthorization(child.id(), app.id()).permissions()).hasSize(1);
      verifyPolicyChange(constraints, role.id(), child.id());
      assertThatThrownBy(() -> roleService.updateRole(role.id(),
          new ConfigureRoleCommand("甲", null, List.of(child.id()), List.of(button.id())))).isInstanceOf(BusinessException.class);
      UserResult admin = userService.getUser(sessions.authenticate(token).userId());
      DepartmentResult team = organization.createDepartment(new ConfigureDepartmentCommand("本部门", admin.departmentId()));
      UserResult manager = userService.createUser(
          new CreateUserCommand("manager", "经理", "123", team.id(), "test-only"));
      expectDeleteConflict(() -> organization.deleteDepartment(team.id()));
      verifyDeletionReferences(manager.id());
      verifyDirectory(directory, admin, manager);
      verifyOperationAccess(token, manager.id());
      userService.replaceUserRoles(manager.id(), admin.roleIds());
      assertThatThrownBy(() -> sessions.login(new LoginCommand("manager", "test-only", "course")))
          .isInstanceOfSatisfying(BusinessException.class, e -> assertThat(e.errorCode()).isEqualTo(ErrorCode.FORBIDDEN));
      List<Long> assignments = new ArrayList<>(admin.roleIds());
      assignments.add(child.id());
      userService.replaceUserRoles(admin.id(), assignments);
      String adminCourseToken = sessions.login(new LoginCommand("admin", "test-only", "course")).accessToken();
      userService.replaceUserRoles(manager.id(), assignments);
      ConstraintResult limit = constraints.createConstraint(new ConfigureConstraintCommand("角色限额", TargetType.UR,
          new RuleSpec.Cardinality(role.id(), 2)));
      assertThat(limit.usage().count()).isEqualTo(2);
      assertThatThrownBy(() -> constraints.updateConstraint(limit.id(), new ConfigureConstraintCommand("缩减",
          TargetType.UR, new RuleSpec.Cardinality(role.id(), 1))))
          .isInstanceOfSatisfying(BusinessException.class, e -> assertThat(e.errorCode()).isEqualTo(ErrorCode.CONSTRAINT_VIOLATION));
      assertThat(constraints.getConstraint(limit.id())).isEqualTo(limit);
      String managerToken = sessions.login(new LoginCommand("manager", "test-only", "permission-center")).accessToken();
      String courseToken = sessions.login(new LoginCommand("manager", "test-only", "course")).accessToken();
      selectSession(authentication, controller, managerToken);
      assertThat(authentication.currentIdentity().userId()).isEqualTo(manager.id());
      assertThatThrownBy(() -> userService.getUser(admin.id()))
          .isInstanceOfSatisfying(BusinessException.class, e -> assertThat(e.errorCode()).isEqualTo(ErrorCode.FORBIDDEN));
      Usage usage = constraints.getConstraint(limit.id()).usage();
      assertThat(usage.count()).isEqualTo(2);
      assertThat(usage.holders()).extracting(Holder::id).containsExactly(manager.id());
      selectSession(authentication, controller, courseToken);
      assertThat(checks.listApiAuthorities()).containsExactly("read");
      assertThat(checks.getApiAuthority("listDepartments")).isFalse();
      mvc.perform(get("/auth/users/{userId}", admin.id()).header("Authorization", "Bearer " + courseToken))
          .andExpect(status().isForbidden());
      sessions.logout(courseToken);
      assertThatThrownBy(() -> sessions.authenticate(courseToken))
          .isInstanceOfSatisfying(BusinessException.class,
              e -> assertThat(e.errorCode()).isEqualTo(ErrorCode.UNAUTHENTICATED));
      assertThat(sessions.authenticate(managerToken).userId()).isEqualTo(manager.id());
      selectSession(authentication, controller, managerToken);
      sessions.logout(managerToken);
      selectSession(authentication, controller, token);
      ConstraintResult dependency = constraints.createConstraint(new ConfigureConstraintCommand("前置角色", TargetType.UR,
          new RuleSpec.Cooccurrence(child.id(), List.of(role.id()))));
      verifyCombinedViolations(roleService, constraints, child.id(), button.id(), dependency.id());
      assertThatThrownBy(() -> constraints.createConstraint(new ConfigureConstraintCommand("循环", TargetType.UR,
          new RuleSpec.Cooccurrence(role.id(), List.of(child.id())))))
          .isInstanceOfSatisfying(BusinessException.class, e -> assertThat(e.errorCode()).isEqualTo(ErrorCode.CONFLICT));
      assertThatThrownBy(() -> constraints.createConstraint(new ConfigureConstraintCommand("互斥", TargetType.UR,
          new RuleSpec.Mutex(List.of(role.id(), child.id())))))
          .isInstanceOfSatisfying(BusinessException.class, e -> assertThat(e.errorCode()).isEqualTo(ErrorCode.CONSTRAINT_VIOLATION));
      for (ConstraintResult saved : List.of(limit, dependency)) {
        constraints.changeConstraintStatus(saved.id(), ResourceStatus.DISABLED);
        constraints.deleteConstraint(saved.id());
      }
      userService.replaceUserRoles(admin.id(), admin.roleIds());
      String remainingToken = sessions.login(new LoginCommand("manager", "test-only", "course")).accessToken();
      userService.replaceUserRoles(manager.id(), List.of());
      userService.deleteUser(manager.id());
      assertThat(sessionRecords.existsById(tokens.hashToken(remainingToken))).isFalse();
      assertThatThrownBy(() -> sessions.authenticate(remainingToken))
          .isInstanceOfSatisfying(BusinessException.class, e -> assertThat(e.errorCode()).isEqualTo(ErrorCode.UNAUTHENTICATED));
      organization.deleteDepartment(team.id());
      ConstraintResult rule = constraints.createConstraint(new ConfigureConstraintCommand("限额", TargetType.RP,
          new RuleSpec.Cardinality(button.id(), 1)));
      assertThat(rule.usage().count()).isOne();
      assertThatThrownBy(() -> roleService.updateRole(child.id(),
          new ConfigureRoleCommand("乙", null, List.of(), List.of(button.id()))))
          .isInstanceOfSatisfying(BusinessException.class, e -> assertThat(e.errorCode()).isEqualTo(ErrorCode.CONSTRAINT_VIOLATION));
      assertThat(roleService.getRole(child.id()).parentRoleIds()).containsExactly(role.id());
      constraints.changeConstraintStatus(rule.id(), ResourceStatus.DISABLED);
      constraints.deleteConstraint(rule.id());
      roleService.updateRole(child.id(), new ConfigureRoleCommand("乙", null, List.of(), List.of()));
      roleService.deleteRole(child.id());
      roleService.deleteRole(role.id());
      apis.updateApi(app.id(), api.id(), new ConfigureApiCommand("read", RequestMethod.GET, "/read", List.of()));
      apis.deleteApi(app.id(), api.id());
      catalog.deletePermission(app.id(), button.id());
      assertThat(sessionRecords.existsById(tokens.hashToken(adminCourseToken))).isTrue();
      applications.deleteApplication(app.id());
      assertThat(sessionRecords.existsById(tokens.hashToken(adminCourseToken))).isFalse();
      assertThat(sessions.authenticate(token).userId()).isEqualTo(admin.id());
      sessions.logout(token);
      assertThatThrownBy(() -> sessions.authenticate(token)).isInstanceOf(BusinessException.class);

      String activeToken = sessions.login(adminLogin).accessToken();
      selectSession(authentication, controller, activeToken);
      Long centerId = apps.findByCode("permission-center").orElseThrow().getId();
      applications.changeApplicationStatus(centerId, ResourceStatus.DISABLED);
      assertThat(apps.findById(centerId).orElseThrow().getStatus()).isEqualTo(ResourceStatus.DISABLED);
      assertThatThrownBy(() -> sessions.authenticate(activeToken))
          .isInstanceOfSatisfying(BusinessException.class, e -> assertThat(e.errorCode()).isEqualTo(ErrorCode.UNAUTHENTICATED));
      assertThatThrownBy(() -> sessions.login(adminLogin))
          .isInstanceOfSatisfying(BusinessException.class, e -> assertThat(e.errorCode()).isEqualTo(ErrorCode.FORBIDDEN));
    } finally {
      RequestContextHolder.resetRequestAttributes();
    }
  }

  /** 每一步只留下待验证的引用，解除后应允许删除。 */
  private void verifyDeletionReferences(Long userId) {
    Long app = applications.createApplication(new CreateApplicationCommand("实验系统", "lab")).id();
    Long menu = catalog.createPermission(app, new ConfigurePermissionCommand(
        "实验", "lab:view", PermissionType.MENU, null, List.of())).id();
    expectDeleteConflict(() -> applications.deleteApplication(app));

    Long role = roleService.createRole(new ConfigureRoleCommand("实验员", null, List.of(), List.of(menu))).id();
    expectDeleteConflict(() -> catalog.deletePermission(app, menu));
    userService.replaceUserRoles(userId, List.of(role));
    expectDeleteConflict(() -> roleService.deleteRole(role));
    userService.replaceUserRoles(userId, List.of());

    Long ur = constraints.createConstraint(new ConfigureConstraintCommand(
        "角色引用", TargetType.UR, new RuleSpec.Cardinality(role, 1))).id();
    constraints.changeConstraintStatus(ur, ResourceStatus.DISABLED);
    expectDeleteConflict(() -> roleService.deleteRole(role));
    constraints.deleteConstraint(ur);
    roleService.deleteRole(role);

    Long rp = constraints.createConstraint(new ConfigureConstraintCommand(
        "权限引用", TargetType.RP, new RuleSpec.Cardinality(menu, 1))).id();
    constraints.changeConstraintStatus(rp, ResourceStatus.DISABLED);
    expectDeleteConflict(() -> catalog.deletePermission(app, menu));
    constraints.deleteConstraint(rp);

    Long api = apis.createApi(app, new ConfigureApiCommand("list", RequestMethod.GET, "/lab", List.of(menu))).id();
    expectDeleteConflict(() -> catalog.deletePermission(app, menu));
    apis.updateApi(app, api, new ConfigureApiCommand("list", RequestMethod.GET, "/lab", List.of()));
    catalog.deletePermission(app, menu);
    expectDeleteConflict(() -> applications.deleteApplication(app));
    apis.deleteApi(app, api);
    applications.deleteApplication(app);
    assertThat(applications.listApplications()).extracting(ApplicationResult::id).doesNotContain(app);
  }

  private void expectDeleteConflict(Runnable delete) {
    assertThatThrownBy(delete::run).isInstanceOfSatisfying(BusinessException.class,
        error -> assertThat(error.errorCode()).isEqualTo(ErrorCode.CONFLICT));
  }

  /** 仅授予登录权的用户可查询本人，访问管理操作时应在参数绑定和目标查询前被拒绝。 */
  private void verifyOperationAccess(String adminToken, Long managerId) throws Exception {
    Long centerId = apps.findByCode("permission-center").orElseThrow().getId();
    Long loginId = permissions.findByApplicationIdAndCode(centerId, "application:login").orElseThrow().getId();
    RoleResult visitor = roleService.createRole(new ConfigureRoleCommand("仅登录", null, List.of(), List.of(loginId)));
    userService.replaceUserRoles(managerId, List.of(visitor.id()));
    String token = sessions.login(new LoginCommand("manager", "test-only", "permission-center")).accessToken();
    String bearer = "Bearer " + token;
    mvc.perform(get("/api/v1/departments")).andExpect(status().isUnauthorized());
    mvc.perform(get("/auth/me").header("Authorization", bearer)).andExpect(status().isOk());
    mvc.perform(get("/api/v1/departments/{id}", Long.MAX_VALUE).header("Authorization", bearer))
        .andExpect(status().isForbidden());
    mvc.perform(post("/api/v1/departments").header("Authorization", bearer)).andExpect(status().isForbidden());
    mvc.perform(get("/api/v1/departments").header("Authorization", "Bearer " + adminToken))
        .andExpect(status().isOk());
    mvc.perform(get("/api/v1/departments/{id}", Long.MAX_VALUE).header("Authorization", "Bearer " + adminToken))
        .andExpect(status().isNotFound());
    selectSession(authentication, controller, adminToken);
    sessions.logout(token);
    userService.replaceUserRoles(managerId, List.of());
    roleService.deleteRole(visitor.id());
  }

  /** 接入方按部门逐级查询，直属用户列表不能混入下级成员。 */
  private void verifyDirectory(IdentityDirectoryUseCase directory, UserResult admin, UserResult manager) {
    assertThat(directory.lookupIdentityUser(manager.id()).no()).isEqualTo("manager");
    assertThat(directory.listIdentityDepartments(new ListIdentityDepartmentsQuery(admin.departmentId(), null, 1, 10))
        .items()).singleElement().satisfies(item -> {
          assertThat(item.id()).isEqualTo(manager.departmentId());
          assertThat(item.hasChildren()).isFalse();
        });
    ListIdentityDepartmentUsersQuery query = new ListIdentityDepartmentUsersQuery("MANAGER", 1, 10);
    assertThat(directory.listIdentityDepartmentUsers(admin.departmentId(), query).items()).isEmpty();
    assertThat(directory.listIdentityDepartmentUsers(manager.departmentId(), query).items())
        .singleElement().satisfies(user -> assertThat(user.name()).isEqualTo("经理"));
    assertThatThrownBy(() -> directory.lookupIdentityUser(Long.MAX_VALUE))
        .isInstanceOfSatisfying(BusinessException.class, e -> assertThat(e.errorCode()).isEqualTo(ErrorCode.NOT_FOUND));
  }

  /** 取消父角色并直接授予其权限，同时违反 UR 共现和 RP 基数，角色配置整体回滚。 */
  private void verifyCombinedViolations(RoleUseCase roles, ConstraintUseCase constraints, Long childId,
      Long permissionId, Long dependencyId) {
    RoleResult original = roles.getRole(childId);
    ConstraintResult limit = constraints.createConstraint(new ConfigureConstraintCommand(
        "直接授权限额", TargetType.RP, new RuleSpec.Cardinality(permissionId, 1)));
    assertThat(limit.usage().count()).isOne();
    ConfigureRoleCommand change = new ConfigureRoleCommand(original.name(), "变更", List.of(), List.of(permissionId));
    assertThatThrownBy(() -> roles.updateRole(childId, change))
        .isInstanceOfSatisfying(BusinessException.class, error -> {
          assertThat(error.errorCode()).isEqualTo(ErrorCode.CONSTRAINT_VIOLATION);
          assertThat(error.violations()).extracting(BusinessException.ConstraintViolation::ruleId)
              .containsExactlyInAnyOrder(limit.id(), dependencyId);
        });
    assertThat(roles.getRole(childId)).isEqualTo(original);
    assertThat(constraints.getConstraint(limit.id())).isEqualTo(limit);
    constraints.changeConstraintStatus(limit.id(), ResourceStatus.DISABLED);
    constraints.deleteConstraint(limit.id());
  }

  /** 停用角色仍占用名称。修改自身可保留原名，改名冲突时保留原配置。 */
  private void verifyUniqueRoleName(RoleUseCase roles, RoleResult parent, RoleResult child) {
    roles.changeRoleStatus(parent.id(), ResourceStatus.DISABLED);
    ConfigureRoleCommand duplicate = new ConfigureRoleCommand(parent.name(), "", List.of(), List.of());
    assertThatThrownBy(() -> roles.createRole(duplicate))
        .isInstanceOfSatisfying(BusinessException.class, e -> assertThat(e.errorCode()).isEqualTo(ErrorCode.CONFLICT));
    assertThatThrownBy(() -> roles.updateRole(child.id(),
        new ConfigureRoleCommand(" " + parent.name() + " ", "", List.of(), List.of())))
        .isInstanceOfSatisfying(BusinessException.class, e -> assertThat(e.errorCode()).isEqualTo(ErrorCode.CONFLICT));
    assertThat(roles.getRole(child.id())).isEqualTo(child);
    RoleResult updated = roles.updateRole(child.id(),
        new ConfigureRoleCommand(child.name(), "更新描述", child.parentRoleIds(), child.permissionIds()));
    assertThat(updated.description()).isEqualTo("更新描述");
    roles.changeRoleStatus(parent.id(), ResourceStatus.ACTIVE);
  }

  /** 更换菜单和重启菜单均按最终授权校验，失败时保留原配置。 */
  private void verifyMenuChanges(PermissionUseCase catalog, RoleUseCase roles, ConstraintUseCase constraints,
      Long applicationId, Long apiId) {
    Long menu = catalog.createPermission(applicationId, new ConfigurePermissionCommand(
        "课程", "course:view", PermissionType.MENU, null, List.of())).id();
    Long other = catalog.createPermission(applicationId, new ConfigurePermissionCommand(
        "成绩", "grade:view", PermissionType.MENU, null, List.of())).id();
    PermissionResult button = catalog.createPermission(applicationId, new ConfigurePermissionCommand(
        "查看课程", "course:read", PermissionType.BUTTON, menu, List.of(apiId)));
    Long reader = roles.createRole(new ConfigureRoleCommand(
        "课程读者", null, List.of(), List.of(menu, button.id()))).id();

    ConfigurePermissionCommand move = new ConfigurePermissionCommand(
        "查看成绩", "grade:read", PermissionType.BUTTON, other, List.of());
    assertThatThrownBy(() -> catalog.updatePermission(applicationId, button.id(), move))
        .isInstanceOfSatisfying(BusinessException.class, e -> assertThat(e.errorCode()).isEqualTo(ErrorCode.CONFLICT));
    assertThat(catalog.getPermission(applicationId, button.id())).isEqualTo(button);

    catalog.changePermissionStatus(applicationId, menu, ResourceStatus.DISABLED);
    assertThat(roles.getRoleAuthorization(reader, applicationId).permissions())
        .hasSize(2).allMatch(permission -> !permission.effective());
    Long mutex = constraints.createConstraint(new ConfigureConstraintCommand(
        "菜单与按钮互斥", TargetType.RP, new RuleSpec.Mutex(List.of(menu, button.id())))).id();
    assertThatThrownBy(() -> catalog.changePermissionStatus(applicationId, menu, ResourceStatus.ACTIVE))
        .isInstanceOfSatisfying(BusinessException.class,
            e -> assertThat(e.errorCode()).isEqualTo(ErrorCode.CONSTRAINT_VIOLATION));
    assertThat(catalog.getPermission(applicationId, menu).status()).isEqualTo(ResourceStatus.DISABLED);

    // 应用停用期间可以启用菜单，恢复应用时必须重新校验同一条互斥规则。
    applications.changeApplicationStatus(applicationId, ResourceStatus.DISABLED);
    catalog.changePermissionStatus(applicationId, menu, ResourceStatus.ACTIVE);
    assertThatThrownBy(() -> applications.changeApplicationStatus(applicationId, ResourceStatus.ACTIVE))
        .isInstanceOfSatisfying(BusinessException.class, error -> {
          assertThat(error.errorCode()).isEqualTo(ErrorCode.CONSTRAINT_VIOLATION);
          assertThat(error.violations()).extracting(BusinessException.ConstraintViolation::ruleId).containsExactly(mutex);
        });
    assertThat(applications.getApplication(applicationId).status()).isEqualTo(ResourceStatus.DISABLED);
    constraints.changeConstraintStatus(mutex, ResourceStatus.DISABLED);
    constraints.deleteConstraint(mutex);
    applications.changeApplicationStatus(applicationId, ResourceStatus.ACTIVE);
    roles.deleteRole(reader);
    catalog.updatePermission(applicationId, button.id(), move);
    catalog.deletePermission(applicationId, button.id());
    catalog.deletePermission(applicationId, menu);
    catalog.deletePermission(applicationId, other);
  }

  /** 普通接入应用的启停可通过管理端完成。 */
  private void verifyApplicationStatus(ApplicationUseCase applications, Long otherId) {
    applications.changeApplicationStatus(otherId, ResourceStatus.DISABLED);
    assertThat(applications.getApplication(otherId).status()).isEqualTo(ResourceStatus.DISABLED);
    applications.changeApplicationStatus(otherId, ResourceStatus.ACTIVE);
    assertThat(applications.getApplication(otherId).status()).isEqualTo(ResourceStatus.ACTIVE);
  }

  /** 在角色分配前切换约束，核对数据库字段、成员用途和列表回显。 */
  private void verifyPolicyChange(ConstraintUseCase constraints, Long first, Long second) {
    ConstraintResult limit = constraints.createConstraint(new ConfigureConstraintCommand(
        "切换策略", TargetType.UR, new RuleSpec.Cardinality(first, 2)));
    assertThat(limit.usage().count()).isZero();
    assertThat(constraintRules.findById(limit.id()).orElseThrow().getMaxCount()).isEqualTo(2);
    RuleSpec.Mutex mutex = new RuleSpec.Mutex(List.of(first, second));
    ConstraintResult exclusive = constraints.updateConstraint(limit.id(),
        new ConfigureConstraintCommand("切换策略", TargetType.UR, mutex));
    assertThat(exclusive.rule()).isEqualTo(mutex);
    assertThat(exclusive.usage()).isNull();
    assertThat(constraintRules.findById(limit.id()).orElseThrow().getMaxCount()).isNull();
    RuleSpec.Cooccurrence dependency = new RuleSpec.Cooccurrence(second, List.of(first));
    ConstraintResult required = constraints.updateConstraint(limit.id(),
        new ConfigureConstraintCommand("切换策略", TargetType.UR, dependency));
    assertThat(required.rule()).isEqualTo(dependency);
    assertThat(required.usage()).isNull();
    assertThat(constraints.listConstraints(new ListConstraintsQuery("切换策略", TargetType.UR, null, null, 1, 10))
        .items()).containsExactly(required);
    assertThatThrownBy(() -> constraints.updateConstraint(limit.id(),
        new ConfigureConstraintCommand("无效成员", TargetType.UR, new RuleSpec.Cardinality(Long.MAX_VALUE, 1))))
        .isInstanceOfSatisfying(BusinessException.class, e -> assertThat(e.errorCode()).isEqualTo(ErrorCode.NOT_FOUND));
    assertThat(constraints.getConstraint(limit.id())).isEqualTo(required);
    RuleSpec.Cardinality single = new RuleSpec.Cardinality(second, 1);
    constraints.updateConstraint(limit.id(), new ConfigureConstraintCommand("切换策略", TargetType.UR, single));
    assertThat(constraints.getConstraint(limit.id()).rule()).isEqualTo(single);
    assertThat(constraintMembers.findByRuleIdIn(List.of(limit.id()))).singleElement().satisfies(member -> {
      assertThat(member.getMemberId()).isEqualTo(second);
      assertThat(member.getMemberKind()).isEqualTo(MemberKind.MEMBER);
    });
    constraints.changeConstraintStatus(limit.id(), ResourceStatus.DISABLED);
    constraints.deleteConstraint(limit.id());
  }

  private void selectSession(SessionAuthentication authentication,
      PermissionCheckController controller, String token) throws Exception {
    MockHttpServletRequest request = new MockHttpServletRequest();
    RequestContextHolder.setRequestAttributes(new ServletRequestAttributes(request));
    request.addHeader("Authorization", "Bearer " + token);
    authentication.preHandle(request, new MockHttpServletResponse(), new HandlerMethod(controller, "getIdentityCurrentUser"));
  }
}
