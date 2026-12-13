package com.rbac2.unified;

import com.rbac2.unified.infrastructure.persistence.entity.BusinessApplication;
import com.rbac2.unified.infrastructure.persistence.entity.Permission;
import com.rbac2.unified.infrastructure.persistence.entity.Role;
import com.rbac2.unified.infrastructure.persistence.entity.RoleInheritance;
import com.rbac2.unified.infrastructure.persistence.entity.RolePermission;
import com.rbac2.unified.infrastructure.persistence.entity.UserAccount;
import com.rbac2.unified.infrastructure.persistence.entity.UserRole;
import com.rbac2.unified.infrastructure.persistence.mapper.ApplicationMapper;
import com.rbac2.unified.infrastructure.persistence.mapper.DepartmentMapper;
import com.rbac2.unified.infrastructure.persistence.mapper.OperationLogMapper;
import com.rbac2.unified.infrastructure.persistence.mapper.PermissionMapper;
import com.rbac2.unified.infrastructure.persistence.mapper.PermissionRequestMapper;
import com.rbac2.unified.infrastructure.persistence.mapper.RoleCreationRequestInheritanceMapper;
import com.rbac2.unified.infrastructure.persistence.mapper.RoleCreationRequestMapper;
import com.rbac2.unified.infrastructure.persistence.mapper.RoleInheritanceMapper;
import com.rbac2.unified.infrastructure.persistence.mapper.RoleMapper;
import com.rbac2.unified.infrastructure.persistence.mapper.RolePermissionMapper;
import com.rbac2.unified.infrastructure.persistence.mapper.UserMapper;
import com.rbac2.unified.infrastructure.persistence.mapper.UserRoleMapper;
import com.rbac2.unified.service.port.role.command.ConfigureRoleCommand;
import com.rbac2.unified.service.shared.SessionUser;
import com.rbac2.unified.service.structured.api.StructuredApiService;
import com.rbac2.unified.service.structured.audit.StructuredOperationLogService;
import com.rbac2.unified.service.structured.auth.StructuredPermissionCheckService;
import com.rbac2.unified.service.structured.department.StructuredDepartmentService;
import com.rbac2.unified.service.structured.permission.StructuredPermissionRequestSettlementService;
import com.rbac2.unified.service.structured.permission.StructuredRolePermissionService;
import com.rbac2.unified.service.structured.request.StructuredPermissionRequestService;
import com.rbac2.unified.service.structured.request.StructuredRoleCreationRequestService;
import com.rbac2.unified.service.structured.role.StructuredRoleService;
import com.rbac2.unified.service.structured.user.StructuredUserAuthorizationService;
import java.util.List;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.orm.jpa.DataJpaTest;
import org.springframework.context.annotation.Import;
import org.springframework.test.context.jdbc.Sql;

/**
 * 角色继承相关测试的公共基类。
 *
 * <p>用 {@code @DataJpaTest} 只加载 JPA 和继承规则涉及的服务，由 Hibernate 按实体建表；
 * 提供直接写表的造数方法，让各测试只关注被测的服务行为。
 */
@Sql(statements = "INSERT INTO sys_application (code, name) VALUES ('permission-center', '权限中心')")
@DataJpaTest(
    properties = {"spring.flyway.enabled=false", "spring.jpa.hibernate.ddl-auto=create-drop"},
    showSql = false)
@Import({
  com.rbac2.unified.infrastructure.cache.AuthorizationCacheStore.class,
  org.springframework.boot.autoconfigure.jackson.JacksonAutoConfiguration.class,
  com.rbac2.unified.infrastructure.security.DataProtection.class,
  com.rbac2.unified.infrastructure.security.AuthorizationIntegrity.class,
  com.rbac2.unified.service.structured.permission.StructuredAuthorizationQueryService.class,
  com.rbac2.unified.service.structured.constraint.StructuredConstraintService.class,
  com.rbac2.unified.infrastructure.persistence.ConstraintMemberStore.class,
  com.rbac2.unified.infrastructure.persistence.JpaAuthorizationGraph.class,
  StructuredRoleService.class,
  StructuredRolePermissionService.class,
  StructuredPermissionRequestSettlementService.class,
  StructuredOperationLogService.class,
  com.rbac2.unified.infrastructure.audit.OperationLogReaderAdapter.class,
  com.rbac2.unified.infrastructure.audit.JpaOperationLogWriter.class,
  StructuredDepartmentService.class,
  StructuredUserAuthorizationService.class,
  StructuredPermissionRequestService.class,
  StructuredRoleCreationRequestService.class,
  StructuredPermissionCheckService.class,
  StructuredApiService.class
})
abstract class InheritanceTestSupport {

  @Autowired
  com.rbac2.unified.infrastructure.security.DataProtection protection;

  @Autowired
  com.rbac2.unified.infrastructure.security.AuthorizationIntegrity integrity;

  @Autowired
  StructuredRoleService service;

  @Autowired
  RoleMapper roles;

  @Autowired
  PermissionMapper permissions;

  @Autowired
  RolePermissionMapper grants;

  @Autowired
  RoleInheritanceMapper inheritance;

  @Autowired
  UserMapper users;

  @Autowired
  UserRoleMapper assignments;

  @Autowired
  ApplicationMapper apps;

  @Autowired
  DepartmentMapper departments;

  @Autowired
  StructuredPermissionRequestService requests;

  @Autowired
  PermissionRequestMapper requestRows;

  @Autowired
  StructuredRoleCreationRequestService proposals;

  @Autowired
  RoleCreationRequestMapper proposalRows;

  @Autowired
  RoleCreationRequestInheritanceMapper proposalParents;

  @Autowired
  StructuredPermissionCheckService checks;

  @Autowired
  StructuredUserAuthorizationService authorizations;

  @Autowired
  StructuredApiService apis;

  @Autowired
  OperationLogMapper logs;

  /** 执行管理操作的总管理员。 */
  final SessionUser root = new SessionUser(1000, "admin", "管理员", null, "TOTAL_ADMIN");

  /**
   * 直接写表创建业务角色，并直接配置给定的权限。
   *
   * @param name 角色名称
   * @param ids 直接配置的权限 ID
   * @return 已保存的角色
   */
  Role role(String name, Long... ids) {
    Role r = new Role();
    r.setName(name);
    r.setDescription("");
    r.setRoleType("BUSINESS");
    roles.save(r);
    for (Long id : ids) {
      RolePermission g = new RolePermission();
      g.setRoleId(r.getId());
      g.setPermissionId(id);
      grants.save(g);
    }
    integrity.signRole(r);
    return r;
  }

  /** 直接写表让子角色继承给定的父角色，不经过服务层校验。 */
  void inherits(Role child, Role... parents) {
    for (Role parent : parents) {
      RoleInheritance link = new RoleInheritance();
      link.setRoleId(child.getId());
      link.setInheritedRoleId(parent.getId());
      inheritance.save(link);
    }
  }

  /** 创建名称与编码相同的业务应用。 */
  BusinessApplication app(String code) {
    BusinessApplication a = new BusinessApplication();
    a.setCode(code);
    a.setName(code);
    return apps.save(a);
  }

  /**
   * 创建权限：不指定菜单时为菜单权限，指定菜单时为该菜单下的按钮权限。
   *
   * @param app 所属应用
   * @param code 权限编码，同时用作名称
   * @param menu 按钮所属菜单，为 {@code null} 时创建菜单
   * @return 已保存的权限
   */
  Permission permission(BusinessApplication app, String code, Permission menu) {
    Permission p = new Permission();
    p.setApplicationId(app.getId());
    p.setName(code);
    p.setCode(code);
    p.setType(menu == null ? "MENU" : "BUTTON");
    p.setParentId(menu == null ? null : menu.getId());
    return permissions.save(p);
  }

  /** 创建启用的普通用户（无管理身份、无部门），返回对应的会话用户。 */
  SessionUser user(String name) {
    UserAccount u = new UserAccount();
    u.setUsername(name);
    u.setName(name);
    u.setPasswordHash("hash");
    u.setStatus("ACTIVE");
    protection.protect(u, name, null);
    users.save(u);
    integrity.signUser(u);
    return new SessionUser(u.getId(), name, name, null, "NONE");
  }

  /** 直接写表为用户分配角色。 */
  void assign(SessionUser user, Role role) {
    UserRole a = new UserRole();
    a.setUserId(user.id());
    a.setRoleId(role.getId());
    assignments.save(a);
    integrity.signUser(users.findById(user.id()).orElseThrow());
  }

  /**
   * 构造角色配置请求。
   *
   * @param name 角色名称
   * @param direct 直接配置的权限 ID
   * @param parents 继承的父角色 ID
   * @return 角色配置请求
   */
  ConfigureRoleCommand input(String name, List<Long> direct, List<Long> parents) {
    return new ConfigureRoleCommand(name, "", direct, parents);
  }
}
