package com.rbac2.unified.infrastructure.persistence.gateway.fullpower;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.rbac2.unified.infrastructure.config.FullPowerConstraintConfiguration;
import com.rbac2.unified.infrastructure.security.ProtectedData;
import com.rbac2.unified.service.fullpower.domain.collaboration.ApiDependencies;
import com.rbac2.unified.service.fullpower.domain.collaboration.AuthorizationRuleDependencies;
import com.rbac2.unified.service.fullpower.domain.collaboration.BusinessApplicationDependencies;
import com.rbac2.unified.service.fullpower.domain.collaboration.PermissionDependencies;
import com.rbac2.unified.service.fullpower.domain.collaboration.RoleDependencies;
import com.rbac2.unified.service.fullpower.domain.model.Api;
import com.rbac2.unified.service.fullpower.domain.model.AuthorizationRule;
import com.rbac2.unified.service.fullpower.domain.model.BusinessApplication;
import com.rbac2.unified.service.fullpower.domain.model.Permission;
import com.rbac2.unified.service.fullpower.domain.model.PermissionCatalog;
import com.rbac2.unified.service.fullpower.domain.model.Role;
import com.rbac2.unified.service.fullpower.domain.model.User;
import com.rbac2.unified.service.fullpower.domain.repository.UserRepository;
import com.rbac2.unified.service.port.common.RequestMethod;
import com.rbac2.unified.service.port.common.ResourceStatus;
import com.rbac2.unified.service.port.constraint.TargetType;
import com.rbac2.unified.service.port.department.DepartmentUsageGateway;
import com.rbac2.unified.service.port.error.BusinessException;
import com.rbac2.unified.service.port.error.ErrorCode;
import com.rbac2.unified.service.port.permission.PermissionType;
import java.util.List;
import java.util.Set;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.orm.jpa.DataJpaTest;
import org.springframework.context.annotation.ComponentScan;
import org.springframework.context.annotation.Import;

/** 通过实际 JPA 读写验证 FullPower 跨聚合引用和完整权限目录。 */
@DataJpaTest(showSql = false, properties = {
    "spring.flyway.enabled=false",
    "spring.test.database.replace=none",
    "spring.datasource.url=jdbc:h2:mem:fullpowerGateways;MODE=MySQL",
    "spring.datasource.username=sa",
    "spring.datasource.password=",
    "spring.jpa.hibernate.ddl-auto=create-drop",
    "rbac.aes-key=AAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAA=",
    "rbac.mac-key=AQEBAQEBAQEBAQEBAQEBAQEBAQEBAQEBAQEBAQEBAQE="
})
@ComponentScan({
    "com.rbac2.unified.infrastructure.persistence.adapter.fullpower",
    "com.rbac2.unified.infrastructure.persistence.gateway.fullpower",
    "com.rbac2.unified.infrastructure.persistence.gateway.shared"
})
@Import({
    ProtectedData.class,
    FullPowerConstraintConfiguration.class,
    ApiDependencies.class,
    BusinessApplicationDependencies.class,
    RoleDependencies.class,
    PermissionDependencies.class,
    AuthorizationRuleDependencies.class
})
class FullPowerGatewayTest {
  @Autowired
  private BusinessApplicationDependencies applications;
  @Autowired
  private PermissionDependencies permissions;
  @Autowired
  private RoleDependencies roles;

  @Test
  @DisplayName("停用账号仍占用所属部门和直接角色，解除分配后释放角色")
  void userReferences(
      @Autowired
      DepartmentUsageGateway departments,
      @Autowired
      UserRepository users) {
    Role teacher = teacher();
    User user = users.save(User.restore(null, "teacher", "教师", "13000000000", "x".repeat(60),
        7L, ResourceStatus.DISABLED, Set.of(teacher.getId())));

    assertThat(departments.hasUsers(7L)).isTrue();
    assertThat(departments.hasUsers(8L)).isFalse();
    expectConflict(teacher::delete);

    user.replaceRoles(Set.of());
    users.save(user);
    teacher.delete();
    assertThat(roles.roles().findById(teacher.getId())).isEmpty();
  }

  @Test
  @DisplayName("完整目录保留停用应用和停用权限的配置，按当前状态计算有效权限")
  void permissionCatalog() {
    BusinessApplication course = application("course");
    BusinessApplication grade = application("grade");
    Long view = menu(course).getId();
    Long score = menu(grade).getId();
    Long edit = Permission.create(course.getId(), "编辑", "edit", PermissionType.BUTTON)
        .attach(permissions).configureAndSave(null, List.of()).changeStatus(ResourceStatus.DISABLED).getId();
    Set<Long> all = Set.of(view, score, edit);
    grade.changeStatus(ResourceStatus.DISABLED);

    PermissionCatalog catalog = permissions.permissionCatalogGateway().loadAll();
    catalog.ensureAllExist(all);
    assertThat(catalog.filterActivePermissions(all)).containsExactly(view);
    expectConflict(grade::delete);

    grade.changeStatus(ResourceStatus.ACTIVE);
    assertThat(permissions.permissionCatalogGateway().loadAll().filterActivePermissions(all))
        .containsExactlyInAnyOrder(view, score);
  }

  @Test
  @DisplayName("应用下有接口、权限关联接口或角色时禁止删除，全部解除后允许删除")
  void applicationAndPermissionUsage(
      @Autowired
      ApiDependencies apis) {
    BusinessApplication app = application("course");
    Api api = Api.register(app.getId(), "list", RequestMethod.GET, "/list")
        .attach(apis).saveWithPermissions(Set.of());
    expectConflict(app::delete);

    Permission menu = menu(app);
    api.saveWithPermissions(Set.of(menu.getId()));
    expectConflict(menu::delete);

    api.saveWithPermissions(Set.of());
    api.delete();
    Role teacher = teacher();
    teacher.configureAndSave(Set.of(), Set.of(menu.getId()));
    expectConflict(menu::delete);

    teacher.configureAndSave(Set.of(), Set.of());
    menu.delete();
    app.delete();
    assertThat(applications.applications().findById(app.getId())).isEmpty();
  }

  @Test
  @DisplayName("停用规则仍阻止删除所引用的角色和权限，删除规则后释放引用")
  void disabledRulesStillReferenceMembers(
      @Autowired
      AuthorizationRuleDependencies rules) {
    Role teacher = teacher();
    Permission menu = menu(application("course"));
    AuthorizationRule ur = AuthorizationRule.cardinality("角色限额", TargetType.UR, teacher.getId(), 2)
        .attach(rules).saveConfiguration().changeStatus(ResourceStatus.DISABLED);
    AuthorizationRule rp = AuthorizationRule.cardinality("权限限额", TargetType.RP, menu.getId(), 2)
        .attach(rules).saveConfiguration().changeStatus(ResourceStatus.DISABLED);
    expectConflict(teacher::delete);
    expectConflict(menu::delete);

    ur.delete();
    teacher.delete();
    expectConflict(menu::delete);
    rp.delete();
    menu.delete();
    assertThat(permissions.permissions().findById(menu.getId())).isEmpty();
  }

  private BusinessApplication application(String code) {
    return BusinessApplication.register(code, "测试应用").attach(applications).save();
  }

  private Permission menu(BusinessApplication app) {
    return Permission.create(app.getId(), "查看", "view", PermissionType.MENU)
        .attach(permissions).configureAndSave(null, List.of());
  }

  private Role teacher() {
    return Role.create("教师", null).attach(roles).configureAndSave(Set.of(), Set.of());
  }

  private void expectConflict(Runnable deletion) {
    assertThatThrownBy(deletion::run).isInstanceOfSatisfying(BusinessException.class,
        error -> assertThat(error.errorCode()).isEqualTo(ErrorCode.CONFLICT));
  }
}
