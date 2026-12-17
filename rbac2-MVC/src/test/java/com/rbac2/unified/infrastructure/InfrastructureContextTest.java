package com.rbac2.unified.infrastructure;

import com.rbac2.unified.infrastructure.config.InitialAdministrator;
import com.rbac2.unified.infrastructure.persistence.adapter.ddd.JpaRoleRepositoryAdapter;
import com.rbac2.unified.infrastructure.persistence.adapter.ddd.JpaUserRepositoryAdapter;
import com.rbac2.unified.infrastructure.persistence.repository.ApplicationJpaRepository;
import com.rbac2.unified.infrastructure.persistence.repository.DepartmentJpaRepository;
import com.rbac2.unified.infrastructure.persistence.repository.PermissionJpaRepository;
import com.rbac2.unified.infrastructure.persistence.repository.UserJpaRepository;
import com.rbac2.unified.service.fullpower.domain.collaboration.DepartmentDependencies;
import com.rbac2.unified.service.fullpower.domain.collaboration.UserDependencies;
import com.rbac2.unified.service.fullpower.domain.model.BusinessApplication;
import com.rbac2.unified.service.fullpower.domain.model.LoginSession;
import com.rbac2.unified.service.fullpower.domain.model.PermissionCatalog;
import com.rbac2.unified.service.fullpower.domain.model.RoleHierarchy;
import com.rbac2.unified.service.fullpower.domain.model.User;
import com.rbac2.unified.service.fullpower.domain.repository.BusinessApplicationRepository;
import com.rbac2.unified.service.fullpower.domain.repository.PermissionRepository;
import com.rbac2.unified.service.fullpower.domain.repository.RoleRepository;
import com.rbac2.unified.service.port.api.ApiUseCase;
import com.rbac2.unified.service.port.app.ApplicationUseCase;
import com.rbac2.unified.service.port.auth.IdentityDirectoryUseCase;
import com.rbac2.unified.service.port.auth.PermissionCheckUseCase;
import com.rbac2.unified.service.port.auth.SessionUseCase;
import com.rbac2.unified.service.port.common.Authorization;
import com.rbac2.unified.service.port.common.PasswordHasher;
import com.rbac2.unified.service.port.constraint.ConstraintUseCase;
import com.rbac2.unified.service.port.error.BusinessException;
import com.rbac2.unified.service.port.error.ErrorCode;
import com.rbac2.unified.service.port.permission.PermissionUseCase;
import com.rbac2.unified.service.port.role.RoleUseCase;
import com.rbac2.unified.service.port.user.UserUseCase;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.when;

import java.time.Instant;
import java.util.Set;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.mock.env.MockEnvironment;
import org.springframework.transaction.annotation.Transactional;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.bean.override.mockito.MockitoBean;

/** 用用例替身验证两套适配器、配置与 MVC 注册过程。 */
@SpringBootTest(properties = {
    "spring.datasource.url=jdbc:h2:mem:context;MODE=MySQL",
    "spring.datasource.username=sa",
    "spring.datasource.password=",
    "spring.flyway.enabled=false",
    "spring.jpa.hibernate.ddl-auto=create-drop",
    "spring.autoconfigure.exclude=org.springframework.boot.autoconfigure.mongo.MongoAutoConfiguration,"
        + "org.springframework.boot.autoconfigure.data.mongo.MongoDataAutoConfiguration",
    "rbac.aes-key=AAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAA=",
    "rbac.mac-key=AQEBAQEBAQEBAQEBAQEBAQEBAQEBAQEBAQEBAQEBAQE=",
    "rbac.jwt-key=AgICAgICAgICAgICAgICAgICAgICAgICAgICAgICAgI="
})
@MockitoBean(types = {SessionUseCase.class, ApiUseCase.class, ApplicationUseCase.class,
    IdentityDirectoryUseCase.class, PermissionCheckUseCase.class, ConstraintUseCase.class,
    PermissionUseCase.class, RoleUseCase.class, UserUseCase.class,
    org.springframework.data.mongodb.core.MongoTemplate.class})
class InfrastructureContextTest {

  @Test
  @Transactional
  @DisplayName("空库首次管理员使用正式签名，经满血模型登录、校验并注销，重复初始化不重复授权")
  void initialLogin(@Autowired DepartmentJpaRepository departments, @Autowired ApplicationJpaRepository applications,
      @Autowired PermissionJpaRepository permissions, @Autowired JpaRoleRepositoryAdapter roles, @Autowired JpaUserRepositoryAdapter users,
      @Autowired PasswordHasher hasher, @Autowired UserJpaRepository accounts, @Autowired JdbcTemplate jdbc,
      @Autowired UserDependencies dependencies, @Autowired BusinessApplicationRepository apps,
      @Autowired RoleRepository fullRoles,
      @Autowired PermissionRepository fullPermissions) {
    jdbc.update("insert into sys_department(name) values ('根')");
    jdbc.update("insert into sys_application(code,name,status) values ('permission-center','权限中心','ACTIVE')");
    BusinessApplication app = apps.findByCode("permission-center").orElseThrow();
    jdbc.update("""
        insert into sys_permission(application_id,code,name,type,status)
        values (?,'application:login','登录','BUTTON','ACTIVE')
        """, app.getId());
    MockEnvironment env = new MockEnvironment().withProperty("RBAC_ADMIN_PHONE", "13000000000")
        .withProperty("RBAC_ADMIN_PASSWORD", "test-only");
    InitialAdministrator initializer = new InitialAdministrator(env, departments, applications, permissions,
        roles, users, hasher, accounts);
    initializer.run(null);
    initializer.run(null);
    assertThat(accounts.count()).isOne();
    assertThat(roles.findAll()).hasSize(1);
    User admin = dependencies.users().findByUsername("admin").orElseThrow().attach(dependencies);
    LoginSession session = admin.login("test-only", app, new RoleHierarchy(fullRoles.findAll()),
        new PermissionCatalog(fullPermissions.findAll(), Set.of(app.getId())), Instant.now().plusSeconds(300));
    dependencies.tokens().verifyToken(session.getIssuedToken().rawToken());
    LoginSession restored = dependencies.sessions().findByTokenHash(session.getTokenHash()).orElseThrow();
    assertThat(restored.authenticate(Instant.now(), admin, app)).isEqualTo(admin.getId());
    session.logout();
    assertThat(dependencies.sessions().findByTokenHash(session.getTokenHash())).isEmpty();
  }

  @Test
  @DisplayName("部门共用的授权端口按接口标识放行或拒绝")
  void authorization(@Autowired DepartmentDependencies dependencies, @Autowired PermissionCheckUseCase checks) {
    Authorization authorization = dependencies.authorization();
    when(checks.getApiAuthority("createDepartment")).thenReturn(true);
    authorization.requireAccess("createDepartment");
    assertThatThrownBy(() -> authorization.requireAccess("deleteDepartment"))
        .isInstanceOfSatisfying(BusinessException.class,
            error -> assertThat(error.errorCode()).isEqualTo(ErrorCode.FORBIDDEN));
  }

  @Test
  @DisplayName("依赖装配使用满血模型自己的仓储")
  void dependencies(@Autowired DepartmentDependencies departments, @Autowired UserDependencies users) {
    assertThat(departments.departments().findAll()).isEmpty();
    assertThat(users.users().findAll()).isEmpty();
  }
}
