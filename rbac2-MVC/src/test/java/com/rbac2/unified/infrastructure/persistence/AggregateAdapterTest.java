package com.rbac2.unified.infrastructure.persistence;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.rbac2.unified.infrastructure.config.FullPowerConstraintConfiguration;
import com.rbac2.unified.infrastructure.security.ProtectedData;
import com.rbac2.unified.service.ddd.domain.gateway.PermissionCatalogGateway;
import com.rbac2.unified.service.ddd.domain.model.*;
import com.rbac2.unified.service.ddd.domain.repository.*;
import com.rbac2.unified.service.fullpower.application.app.BusinessApplicationCatalogService;
import com.rbac2.unified.service.fullpower.domain.collaboration.AuthorizationRuleDependencies;
import com.rbac2.unified.service.fullpower.domain.collaboration.BusinessApplicationDependencies;
import com.rbac2.unified.service.fullpower.domain.collaboration.PermissionDependencies;
import com.rbac2.unified.service.fullpower.domain.collaboration.RoleDependencies;
import com.rbac2.unified.service.port.app.command.CreateApplicationCommand;
import com.rbac2.unified.service.port.common.RequestMethod;
import com.rbac2.unified.service.port.common.ResourceStatus;
import com.rbac2.unified.service.port.constraint.TargetType;
import com.rbac2.unified.service.port.error.BusinessException;
import com.rbac2.unified.service.port.error.ErrorCode;
import com.rbac2.unified.service.port.permission.PermissionType;
import com.rbac2.unified.service.port.permission.PermissionUsageGateway;
import com.rbac2.unified.service.port.role.RoleUsageGateway;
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
@ComponentScan({
    "com.rbac2.unified.infrastructure.persistence.adapter.ddd",
    "com.rbac2.unified.infrastructure.persistence.adapter.fullpower",
    "com.rbac2.unified.infrastructure.persistence.gateway.ddd",
    "com.rbac2.unified.infrastructure.persistence.gateway.fullpower",
    "com.rbac2.unified.infrastructure.persistence.gateway.shared"
})
@Import({ProtectedData.class, FullPowerConstraintConfiguration.class, BusinessApplicationDependencies.class, PermissionDependencies.class,
    RoleDependencies.class, AuthorizationRuleDependencies.class})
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
  @DisplayName("两套仓储只查询指定部门，按用户 ID 排序并恢复资料和直接角色")
  void usersByDepartmentIds() {
    User alice = account();
    users.save(User.create("bob", "其他部门", "13100000000", "x".repeat(60), 3L));
    User carol = users.save(User.create("carol", "同范围", "13200000000", "x".repeat(60), 2L));
    em.flush();
    em.clear();

    assertThat(users.findByDepartmentIds(List.of(1L))).singleElement().satisfies(item -> {
      assertThat(item.getName()).isEqualTo(alice.getName());
      assertThat(item.getPhone()).isEqualTo(alice.getPhone());
      assertThat(item.getRoleIds()).isEqualTo(alice.getRoleIds());
    });
    assertThat(fullUsers.findByDepartmentIds(List.of(1L))).singleElement().satisfies(item -> {
      assertThat(item.getName()).isEqualTo(alice.getName());
      assertThat(item.getPhone()).isEqualTo(alice.getPhone());
      assertThat(item.getRoleIds()).isEqualTo(alice.getRoleIds());
    });
    List<Long> scope = List.of(2L, 1L);
    assertThat(users.findByDepartmentIds(scope)).extracting(User::getId)
        .containsExactly(alice.getId(), carol.getId());
    assertThat(fullUsers.findByDepartmentIds(scope)).extracting(item -> item.getId())
        .containsExactly(alice.getId(), carol.getId());
    assertThat(users.findByDepartmentIds(List.of())).isEmpty();
    assertThat(fullUsers.findByDepartmentIds(List.of())).isEmpty();
  }

  @Test
  @DisplayName("按部门查询只校验范围内用户的角色关联完整性")
  void verifyAssignmentsWithinDepartmentScope() {
    Long id = account().getId();
    sql.update("delete from sys_user_role where user_id=?", id);
    assertThat(users.findByDepartmentIds(Set.of(2L))).isEmpty();
    assertThat(fullUsers.findByDepartmentIds(Set.of(2L))).isEmpty();
    assertThatThrownBy(() -> users.findByDepartmentIds(Set.of(1L))).hasMessageContaining("完整性");
    assertThatThrownBy(() -> fullUsers.findByDepartmentIds(Set.of(1L))).hasMessageContaining("完整性");
  }

  @Test
  @DisplayName("检测用户角色关联被移除")
  void userRoles() {
    Long id = account().getId();
    sql.update("delete from sys_user_role where user_id=?", id);
    assertThatThrownBy(() -> fullUsers.findById(id)).hasMessageContaining("完整性");
  }

  @Test
  @DisplayName("两套仓储按名称查到停用角色和完整关联，改名后释放旧名称")
  void findRoleByName(
      @Autowired
      BusinessApplicationRepository applications,
      @Autowired
      PermissionRepository permissions) {
    Long appId = applications.save(BusinessApplication.register("course", "课程")).getId();
    Long view = permissions.save(Permission.create(appId, "课程列表", "view", PermissionType.MENU, null)).getId();
    Role parent = roles.save(Role.create("教师", null));
    Role child = roles.save(Role.restore(null, "助教", null, ResourceStatus.DISABLED,
        Set.of(parent.getId()), Set.of(view)));
    em.flush();
    em.clear();

    Role found = roles.findByName("助教").orElseThrow();
    assertThat(found.getId()).isEqualTo(child.getId());
    assertThat(found.isActive()).isFalse();
    assertThat(found.getParentIds()).containsExactly(parent.getId());
    assertThat(found.getPermissionIds()).containsExactly(view);
    assertThat(fullRoles.findByName("助教")).hasValueSatisfying(item -> {
      assertThat(item.getId()).isEqualTo(child.getId());
      assertThat(item.isActive()).isFalse();
      assertThat(item.getParentIds()).containsExactly(parent.getId());
      assertThat(item.getPermissionIds()).containsExactly(view);
    });
    found.updateBasicInfo(" 课程助教 ", null);
    roles.save(found);
    em.flush();
    em.clear();
    assertThat(roles.findByName("助教")).isEmpty();
    assertThat(fullRoles.findByName("助教")).isEmpty();
    assertThat(fullRoles.findByName("课程助教")).map(item -> item.getId()).contains(child.getId());
  }

  @Test
  @DisplayName("FullPower 允许保留原名，禁止与停用角色重名，删除后可复用名称")
  void fullPowerRoleNames(
      @Autowired
      RoleDependencies dependencies) {
    Role disabled = Role.create(" 助教 ", null);
    disabled.changeStatus(ResourceStatus.DISABLED);
    Role saved = roles.save(disabled);
    assertThatThrownBy(() -> createRole(" 助教 ", dependencies)).isInstanceOfSatisfying(BusinessException.class,
        error -> assertThat(error.errorCode()).isEqualTo(ErrorCode.CONFLICT));

    com.rbac2.unified.service.fullpower.domain.model.Role teacher = createRole("教师", dependencies);
    assertThat(teacher.update(" 教师 ", "新说明", Set.of(), Set.of()).getDescription()).isEqualTo("新说明");
    assertThatThrownBy(() -> teacher.update(" 助教 ", null, Set.of(), Set.of()))
        .isInstanceOfSatisfying(BusinessException.class, error ->
            assertThat(error.errorCode()).isEqualTo(ErrorCode.CONFLICT));
    assertThat(roles.findById(teacher.getId())).map(Role::getName).contains("教师");

    roles.delete(saved);
    em.flush();
    assertThat(createRole(" 助教 ", dependencies).getName()).isEqualTo("助教");
  }

  private com.rbac2.unified.service.fullpower.domain.model.Role createRole(String name, RoleDependencies dependencies) {
    return com.rbac2.unified.service.fullpower.domain.model.Role.create(name, null)
        .attach(dependencies).configureAndSave(Set.of(), Set.of());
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
  @DisplayName("DDD 仅在新增时写入应用编码，更新时保留原编码并保存名称和状态")
  void preserveRegisteredApplicationCode(
      @Autowired
      BusinessApplicationRepository applications) {
    BusinessApplication created = applications.save(BusinessApplication.register("course", "课程系统"));
    assertThat(created.getCode()).isEqualTo("course");

    BusinessApplication update = BusinessApplication.restore(
        created.getId(), "different-code", "课程管理系统", ResourceStatus.DISABLED);
    BusinessApplication saved = applications.save(update);
    em.flush();
    em.clear();

    assertThat(saved.getCode()).isEqualTo("course");
    BusinessApplication reloaded = applications.findById(created.getId()).orElseThrow();
    assertThat(reloaded.getCode()).isEqualTo("course");
    assertThat(reloaded.getName()).isEqualTo("课程管理系统");
    assertThat(reloaded.getStatus()).isEqualTo(ResourceStatus.DISABLED);
  }

  @Test
  @DisplayName("两套目录各自恢复完整配置，保留停用项并按应用和权限状态计算有效集合")
  void independentPermissionCatalogs(
      @Autowired
      BusinessApplicationRepository applications,
      @Autowired
      PermissionRepository permissions,
      @Autowired
      PermissionCatalogGateway ddd,
      @Autowired
      com.rbac2.unified.service.fullpower.domain.gateway.PermissionCatalogGateway fullPower) {
    BusinessApplication course = applications.save(BusinessApplication.register("course", "课程"));
    BusinessApplication grade = applications.save(BusinessApplication.register("grade", "成绩"));
    Long view = permissions.save(Permission.create(course.getId(), "查看", "view", PermissionType.MENU, null)).getId();
    Long score = permissions.save(Permission.create(grade.getId(), "成绩", "view", PermissionType.MENU, null)).getId();
    Permission edit = Permission.create(course.getId(), "编辑", "edit", PermissionType.BUTTON, null);
    edit.changeStatus(ResourceStatus.DISABLED);
    Set<Long> ids = Set.of(view, score, permissions.save(edit).getId());
    grade.changeStatus(ResourceStatus.DISABLED);
    applications.save(grade);
    em.flush();
    em.clear();

    PermissionCatalog dddCatalog = ddd.loadAll();
    com.rbac2.unified.service.fullpower.domain.model.PermissionCatalog fullCatalog = fullPower.loadAll();
    dddCatalog.ensureAllExist(ids);
    fullCatalog.ensureAllExist(ids);
    assertThat(dddCatalog.filterActivePermissions(ids)).containsExactly(view);
    assertThat(fullCatalog.filterActivePermissions(ids)).containsExactly(view);

    grade.changeStatus(ResourceStatus.ACTIVE);
    applications.save(grade);
    assertThat(ddd.loadAll().filterActivePermissions(ids)).containsExactlyInAnyOrder(view, score);
    assertThat(fullPower.loadAll().filterActivePermissions(ids)).containsExactlyInAnyOrder(view, score);
  }

  @Test
  @DisplayName("DDD 按所属应用查询权限，区分不同应用的同名标识并包含停用权限")
  void findPermissionsByApplication(
      @Autowired
      BusinessApplicationRepository applications,
      @Autowired
      PermissionRepository permissions) {
    Long course = applications.save(BusinessApplication.register("course", "课程")).getId();
    Long grade = applications.save(BusinessApplication.register("grade", "成绩")).getId();
    Permission menu = permissions.save(Permission.create(course, "课程", "view", PermissionType.MENU, null));
    Permission other = permissions.save(Permission.create(grade, "成绩", "view", PermissionType.MENU, null));
    Permission edit = Permission.create(course, "编辑", "edit", PermissionType.BUTTON, menu);
    edit.changeStatus(ResourceStatus.DISABLED);
    Long editId = permissions.save(edit).getId();
    em.flush();
    em.clear();

    assertThat(permissions.findByApplicationId(course)).extracting(Permission::getId)
        .containsExactlyInAnyOrder(menu.getId(), editId);
    assertThat(permissions.findByApplicationIdAndCode(course, "view")).map(Permission::getId).contains(menu.getId());
    assertThat(permissions.findByApplicationIdAndCode(grade, "view")).map(Permission::getId).contains(other.getId());
    assertThat(permissions.findByApplicationIdAndCode(course, "edit")).map(Permission::getId).contains(editId);
    assertThat(permissions.findByApplicationIdAndCode(grade, "edit")).isEmpty();
  }

  @Test
  @DisplayName("DDD 更新权限时保留原应用，允许修改权限标识、名称和状态")
  void preservePermissionApplication(
      @Autowired
      BusinessApplicationRepository applications,
      @Autowired
      PermissionRepository permissions) {
    Long course = applications.save(BusinessApplication.register("course", "课程")).getId();
    Long grade = applications.save(BusinessApplication.register("grade", "成绩")).getId();
    Permission created = permissions.save(Permission.create(course, "查看", "view", PermissionType.MENU, null));
    Permission saved = permissions.save(Permission.restore(
        created.getId(), grade, null, "课程列表", "course:list", PermissionType.MENU, ResourceStatus.DISABLED));
    em.flush();
    em.clear();

    assertThat(saved.getApplicationId()).isEqualTo(course);
    Permission reloaded = permissions.findById(created.getId()).orElseThrow();
    assertThat(reloaded.getApplicationId()).isEqualTo(course);
    assertThat(reloaded.getName()).isEqualTo("课程列表");
    assertThat(reloaded.getCode()).isEqualTo("course:list");
    assertThat(reloaded.getStatus()).isEqualTo(ResourceStatus.DISABLED);
  }

  @Test
  @DisplayName("FullPower 按应用查询权限，区分同名标识并包含停用权限")
  void findFullPowerPermissionsByApplication(
      @Autowired
      BusinessApplicationDependencies apps,
      @Autowired
      PermissionDependencies dependencies) {
    Long course = registerFullPowerApplication(apps, "course");
    Long grade = registerFullPowerApplication(apps, "grade");
    Long courseView = saveFullPowerMenu(dependencies, course, "课程");
    Long gradeView = saveFullPowerMenu(dependencies, grade, "成绩");
    com.rbac2.unified.service.fullpower.domain.model.Permission edit =
        com.rbac2.unified.service.fullpower.domain.model.Permission
            .restore(null, course, null, "编辑", "edit", PermissionType.BUTTON, ResourceStatus.DISABLED);
    Long editId = dependencies.permissions().save(edit).getId();
    em.flush();
    em.clear();

    assertThat(dependencies.permissions().findByApplicationId(course))
        .extracting(permission -> permission.getId()).containsExactlyInAnyOrder(courseView, editId);
    assertThat(dependencies.permissions().findByApplicationIdAndCode(course, "view"))
        .map(permission -> permission.getId()).contains(courseView);
    assertThat(dependencies.permissions().findByApplicationIdAndCode(grade, "view"))
        .map(permission -> permission.getId()).contains(gradeView);
    assertThat(dependencies.permissions().findByApplicationIdAndCode(course, "edit")).hasValueSatisfying(item -> {
      assertThat(item.getId()).isEqualTo(editId);
      assertThat(item.isActive()).isFalse();
    });
    assertThat(dependencies.permissions().findByApplicationIdAndCode(grade, "edit")).isEmpty();
  }

  @Test
  @DisplayName("FullPower 更新权限时仅变更可编辑字段，保留登记时的所属应用")
  void preserveFullPowerPermissionApplication(
      @Autowired
      BusinessApplicationDependencies apps,
      @Autowired
      PermissionDependencies dependencies) {
    Long course = registerFullPowerApplication(apps, "course");
    Long grade = registerFullPowerApplication(apps, "grade");
    Long id = saveFullPowerMenu(dependencies, course, "查看");
    Long savedApplication = dependencies.permissions().save(com.rbac2.unified.service.fullpower.domain.model.Permission
        .restore(id, grade, null, "课程列表", "course:list", PermissionType.MENU, ResourceStatus.DISABLED)).getApplicationId();
    em.flush();
    em.clear();

    assertThat(savedApplication).isEqualTo(course);
    assertThat(dependencies.permissions().findById(id)).hasValueSatisfying(permission -> {
      assertThat(permission.getApplicationId()).isEqualTo(course);
      assertThat(permission.getName()).isEqualTo("课程列表");
      assertThat(permission.getCode()).isEqualTo("course:list");
      assertThat(permission.getStatus()).isEqualTo(ResourceStatus.DISABLED);
    });
  }

  private Long saveFullPowerMenu(PermissionDependencies dependencies, Long applicationId, String name) {
    return dependencies.permissions().save(com.rbac2.unified.service.fullpower.domain.model.Permission
        .create(applicationId, name, "view", PermissionType.MENU, null)).getId();
  }

  private Long registerFullPowerApplication(BusinessApplicationDependencies apps, String code) {
    return new BusinessApplicationCatalogService(apps)
        .createApplication(new CreateApplicationCommand("测试应用", code)).getId();
  }

  @Test
  @DisplayName("FullPower 仅在新增时写入应用编码，更新时保留原编码并保存名称和状态")
  void preserveFullPowerApplicationCode(
      @Autowired
      BusinessApplicationDependencies dependencies) {
    Long id = registerFullPowerApplication(dependencies, "course");
    String savedCode = dependencies.applications().save(com.rbac2.unified.service.fullpower.domain.model.BusinessApplication
        .restore(id, "different-code", "课程管理系统", ResourceStatus.DISABLED)).getCode();
    em.flush();
    em.clear();

    assertThat(savedCode).isEqualTo("course");
    assertThat(dependencies.applications().findById(id)).hasValueSatisfying(application -> {
      assertThat(application.getCode()).isEqualTo("course");
      assertThat(application.getName()).isEqualTo("课程管理系统");
      assertThat(application.getStatus()).isEqualTo(ResourceStatus.DISABLED);
    });
  }

  @Test
  @DisplayName("FullPower 新建应用默认启用，权限目录为空")
  void registerApplicationWithEmptyPermissions(
      @Autowired
      BusinessApplicationDependencies dependencies) {
    Long id = registerFullPowerApplication(dependencies, "test");
    em.flush();
    em.clear();

    assertThat(dependencies.applications().findById(id).orElseThrow().isActive()).isTrue();
    assertThat(dependencies.usageGateway().hasPermissions(id)).isFalse();
    assertThatThrownBy(() -> registerFullPowerApplication(dependencies, "test"))
        .isInstanceOfSatisfying(BusinessException.class, e -> assertThat(e.errorCode()).isEqualTo(ErrorCode.CONFLICT));
    assertThat(dependencies.applications().findAll()).hasSize(1);
  }

  @Test
  @DisplayName("两套接口仓储按应用隔离同名接口，按权限反查时恢复完整关联")
  void queryApis(
      @Autowired
      BusinessApplicationRepository applications,
      @Autowired
      PermissionRepository permissions,
      @Autowired
      ApiRepository apis,
      @Autowired
      com.rbac2.unified.service.fullpower.domain.repository.ApiRepository fullApis) {
    Long course = applications.save(BusinessApplication.register("course", "课程")).getId();
    Long grade = applications.save(BusinessApplication.register("grade", "成绩")).getId();
    Permission view = permissions.save(Permission.create(course, "查看", "view", PermissionType.MENU, null));
    Permission edit = permissions.save(Permission.create(course, "编辑", "edit", PermissionType.BUTTON, view));
    Set<Long> ids = Set.of(view.getId(), edit.getId());
    Api draft = Api.register(course, "list", RequestMethod.GET, "/list");
    draft.configurePermissions(ids, new PermissionCatalog(List.of(view, edit), Set.of(course)));
    Long courseApi = apis.save(draft).getId();
    Long gradeApi = fullApis.save(com.rbac2.unified.service.fullpower.domain.model.Api
        .register(grade, "list", RequestMethod.GET, "/list")).getId();
    em.flush();
    em.clear();

    assertThat(apis.findByApplicationId(course)).extracting(Api::getId).containsExactly(courseApi);
    assertThat(fullApis.findByApplicationId(grade)).extracting(item -> item.getId()).containsExactly(gradeApi);
    assertThat(apis.findByApplicationIdAndOperationId(grade, "list")).map(Api::getId).contains(gradeApi);
    assertThat(fullApis.findByApplicationIdAndOperationId(course, "list"))
        .map(item -> item.getId()).contains(courseApi);
    assertThat(apis.findByPermissionId(view.getId())).singleElement()
        .satisfies(item -> assertThat(item.getPermissionIds()).isEqualTo(ids));
    assertThat(fullApis.findByPermissionId(edit.getId())).singleElement()
        .satisfies(item -> assertThat(item.getPermissionIds()).isEqualTo(ids));

    draft = apis.findById(courseApi).orElseThrow();
    draft.configurePermissions(Set.of(), new PermissionCatalog(List.of(), Set.of(course)));
    apis.save(draft);
    em.flush();
    em.clear();
    assertThat(apis.findByPermissionId(view.getId())).isEmpty();
    assertThat(fullApis.findByPermissionId(edit.getId())).isEmpty();
  }

  @Test
  @DisplayName("两套仓储更新接口标识和路由时保留首次登记的应用")
  void preserveApiApplication(
      @Autowired
      BusinessApplicationRepository applications,
      @Autowired
      ApiRepository apis,
      @Autowired
      com.rbac2.unified.service.fullpower.domain.repository.ApiRepository fullApis) {
    Long course = applications.save(BusinessApplication.register("course", "课程")).getId();
    Long grade = applications.save(BusinessApplication.register("grade", "成绩")).getId();
    Long id = apis.save(Api.register(course, "list", RequestMethod.GET, "/list")).getId();
    apis.save(Api.restore(id, grade, "create", RequestMethod.POST, "/create", Set.of()));
    em.flush();
    em.clear();
    assertThat(fullApis.findByApplicationIdAndOperationId(course, "create")).hasValueSatisfying(item -> {
      assertThat(item.getHttpMethod()).isEqualTo(RequestMethod.POST);
      assertThat(item.getPath()).isEqualTo("/create");
    });

    fullApis.save(com.rbac2.unified.service.fullpower.domain.model.Api
        .restore(id, grade, "detail", RequestMethod.GET, "/detail", Set.of()));
    em.flush();
    em.clear();
    assertThat(apis.findByApplicationIdAndOperationId(course, "detail")).hasValueSatisfying(item -> {
      assertThat(item.getHttpMethod()).isEqualTo(RequestMethod.GET);
      assertThat(item.getPath()).isEqualTo("/detail");
    });
    assertThat(apis.findByApplicationId(grade)).isEmpty();
    assertThat(fullApis.findByApplicationId(grade)).isEmpty();
  }

  @Test
  @DisplayName("两套仓储切换规则类型和适用关系后保留停用状态，同步成员用途与数量上限")
  void changeRuleConfiguration(
      @Autowired
      AuthorizationRuleRepository rules,
      @Autowired
      AuthorizationRuleDependencies dependencies,
      @Autowired
      RoleUsageGateway roleUsage,
      @Autowired
      PermissionUsageGateway permissionUsage) {
    AuthorizationRule original = AuthorizationRule.mutex("角色互斥", TargetType.UR, Set.of(1L, 2L));
    original.changeStatus(ResourceStatus.DISABLED);
    AuthorizationRule saved = rules.save(original);
    Long id = saved.getId();
    assertThat(roleUsage.isReferencedByRule(1L)).isTrue();
    assertThat(permissionUsage.isReferencedByRule(1L)).isFalse();

    AuthorizationRule dependency = AuthorizationRule.requires("权限共现", TargetType.RP, 2L, Set.of(1L));
    saved.update(dependency.getName(), dependency.getKind(), dependency.getTargetType(),
        dependency.getMaxCount(), dependency.getMembers());
    rules.save(saved);
    em.flush();
    em.clear();

    com.rbac2.unified.service.fullpower.domain.model.AuthorizationRule loaded =
        dependencies.rules().findById(id).orElseThrow().attach(dependencies);
    assertThat(loaded.getStatus()).isEqualTo(ResourceStatus.DISABLED);
    assertThat(loaded.getKind()).isEqualTo("COOCCURRENCE");
    assertThat(loaded.getTargetType()).isEqualTo(TargetType.RP);
    assertThat(loaded.getMembers()).isEqualTo(com.rbac2.unified.service.fullpower.domain.model.AuthorizationRule
        .requires("权限共现", TargetType.RP, 2L, Set.of(1L)).getMembers());
    assertThat(roleUsage.isReferencedByRule(1L)).isFalse();
    assertThat(roleUsage.isReferencedByRule(2L)).isFalse();
    assertThat(permissionUsage.isReferencedByRule(2L)).isTrue();
    assertThat(permissionUsage.isReferencedByRule(1L)).isTrue();

    com.rbac2.unified.service.fullpower.domain.model.AuthorizationRule limit =
        com.rbac2.unified.service.fullpower.domain.model.AuthorizationRule.cardinality("角色上限", TargetType.UR, 2L, 3);
    loaded.update(limit.getName(), limit.getKind(), limit.getTargetType(), limit.getMaxCount(), limit.getMembers());
    dependencies.rules().save(loaded);
    em.flush();
    em.clear();

    AuthorizationRule reloaded = rules.findById(id).orElseThrow();
    assertThat(reloaded.getStatus()).isEqualTo(ResourceStatus.DISABLED);
    assertThat(reloaded.getName()).isEqualTo("角色上限");
    assertThat(reloaded.getKind()).isEqualTo("CARDINALITY");
    assertThat(reloaded.getTargetType()).isEqualTo(TargetType.UR);
    assertThat(reloaded.getMaxCount()).isEqualTo(3);
    assertThat(reloaded.getMembers()).containsExactly(new AuthorizationRule.Member(2L, AuthorizationRule.MemberKind.MEMBER));
    assertThat(permissionUsage.isReferencedByRule(1L)).isFalse();
    assertThat(permissionUsage.isReferencedByRule(2L)).isFalse();
    assertThat(roleUsage.isReferencedByRule(2L)).isTrue();
    rules.delete(reloaded);
    assertThat(roleUsage.isReferencedByRule(2L)).isFalse();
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
