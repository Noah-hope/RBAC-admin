package com.rbac.rbac1unified;

import com.rbac.rbac1unified.dto.RoleDTO;
import com.rbac.rbac1unified.entity.BusinessApplication;
import com.rbac.rbac1unified.entity.Permission;
import com.rbac.rbac1unified.entity.Role;
import com.rbac.rbac1unified.entity.RoleInheritance;
import com.rbac.rbac1unified.entity.RolePermission;
import com.rbac.rbac1unified.entity.UserAccount;
import com.rbac.rbac1unified.entity.UserRole;
import com.rbac.rbac1unified.mapper.ApplicationMapper;
import com.rbac.rbac1unified.mapper.DepartmentMapper;
import com.rbac.rbac1unified.mapper.OperationLogMapper;
import com.rbac.rbac1unified.mapper.PermissionMapper;
import com.rbac.rbac1unified.mapper.PermissionRequestMapper;
import com.rbac.rbac1unified.mapper.RoleCreationRequestInheritanceMapper;
import com.rbac.rbac1unified.mapper.RoleCreationRequestMapper;
import com.rbac.rbac1unified.mapper.RoleInheritanceMapper;
import com.rbac.rbac1unified.mapper.RoleMapper;
import com.rbac.rbac1unified.mapper.RolePermissionMapper;
import com.rbac.rbac1unified.mapper.UserMapper;
import com.rbac.rbac1unified.mapper.UserRoleMapper;
import com.rbac.rbac1unified.service.structured.StructuredApiService;
import com.rbac.rbac1unified.service.structured.StructuredDepartmentService;
import com.rbac.rbac1unified.service.structured.StructuredOperationLogService;
import com.rbac.rbac1unified.service.structured.StructuredPermissionCheckService;
import com.rbac.rbac1unified.service.structured.StructuredPermissionRequestService;
import com.rbac.rbac1unified.service.structured.RequestStatusService;
import com.rbac.rbac1unified.service.structured.StructuredRoleCreationRequestService;
import com.rbac.rbac1unified.service.structured.RolePermissionService;
import com.rbac.rbac1unified.service.structured.StructuredRoleService;
import com.rbac.rbac1unified.service.SessionUser;
import com.rbac.rbac1unified.service.structured.StructuredUserAuthorizationService;
import java.util.List;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.orm.jpa.DataJpaTest;
import org.springframework.test.context.jdbc.Sql;
import org.springframework.context.annotation.Import;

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
  com.rbac.rbac1unified.config.AuthorizationCacheStore.class,
  org.springframework.boot.autoconfigure.jackson.JacksonAutoConfiguration.class,
  com.rbac.rbac1unified.config.DataProtection.class,
  com.rbac.rbac1unified.config.AuthorizationIntegrity.class,
  com.rbac.rbac1unified.service.structured.StructuredAuthorizationQueryService.class,
  com.rbac.rbac1unified.service.structured.StructuredConstraintService.class,
  StructuredRoleService.class,
  RolePermissionService.class,
  RequestStatusService.class,
  StructuredOperationLogService.class,
  StructuredDepartmentService.class,
  StructuredUserAuthorizationService.class,
  StructuredPermissionRequestService.class,
  StructuredRoleCreationRequestService.class,
  StructuredPermissionCheckService.class,
  StructuredApiService.class
})
abstract class InheritanceTestSupport {

  @Autowired
  com.rbac.rbac1unified.config.DataProtection protection;

  @Autowired
  com.rbac.rbac1unified.config.AuthorizationIntegrity integrity;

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
  RoleDTO input(String name, List<Long> direct, List<Long> parents) {
    RoleDTO r = new RoleDTO();
    r.setName(name);
    r.setPermissionIds(direct);
    r.setInheritedRoleIds(parents);
    return r;
  }
}
