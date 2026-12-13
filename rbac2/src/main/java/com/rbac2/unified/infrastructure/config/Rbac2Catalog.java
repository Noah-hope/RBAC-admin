package com.rbac2.unified.infrastructure.config;

import static com.rbac2.unified.infrastructure.persistence.entity.BusinessApplication.PERMISSION_CENTER;
import static com.rbac2.unified.infrastructure.persistence.entity.Permission.LOGIN;
import static com.rbac2.unified.infrastructure.persistence.entity.Permission.LOGIN_CODE;

import com.rbac2.unified.infrastructure.persistence.entity.*;
import com.rbac2.unified.infrastructure.persistence.mapper.*;
import com.rbac2.unified.infrastructure.security.AuthorizationIntegrity;
import java.util.List;
import lombok.RequiredArgsConstructor;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** 为三种实现注册新增管理路由和各应用的固定登录权限。 */
@Service
@Order(20)
@RequiredArgsConstructor
public class Rbac2Catalog implements ApplicationRunner {
  private final ApplicationMapper applications;
  private final PermissionMapper permissions;
  private final ApiMapper apis;
  private final ApiPermissionMapper apiPermissions;
  private final RoleMapper roles;
  private final RolePermissionMapper grants;
  private final AuthorizationIntegrity integrity;

  /** 启动时同步内置路由和固定权限，已有的业务授权由管理员决定。 */
  @Override
  @Transactional
  public void run(ApplicationArguments args) {
    List<BusinessApplication> existing = applications.findAll();
    existing.forEach(this::addLoginPermission);
    BusinessApplication center = applications.findByCode(PERMISSION_CENTER).orElseThrow();
    long id = center.getId();
    Permission constraint = permissions.findByApplicationIdOrderByIdAsc(id).stream()
        .filter(permission -> "constraint:manage".equals(permission.getCode()))
        .findFirst().orElseGet(() -> addPermission(center, "约束管理", "constraint:manage", Permission.MENU));
    Role adminRole = roles.findByRoleType(Role.TOTAL_ADMIN);
    grant(adminRole, constraint);
    Permission login = addLoginPermission(center);
    grant(adminRole, login);
    grant(roles.findByRoleType(Role.DEPARTMENT_ADMIN), login);
    List<Route> routes = List.of(
        new Route("GET", "/constraints", "listConstraints", "constraint:manage"),
        new Route("POST", "/constraints", "createConstraint", "constraint:manage"),
        new Route("GET", "/constraints/{constraintId}", "getConstraint", "constraint:manage"),
        new Route("PUT", "/constraints/{constraintId}", "replaceConstraint", "constraint:manage"),
        new Route("PATCH", "/constraints/{constraintId}", "updateConstraintStatus", "constraint:manage"),
        new Route("DELETE", "/constraints/{constraintId}", "deleteConstraint", "constraint:manage"),
        new Route("DELETE", "/applications/{applicationId}", "deleteApplication", "application:update"),
        new Route("DELETE", "/applications/{applicationId}/permissions/{permissionId}", "deletePermission", "permission:update"),
        new Route("DELETE", "/users/{userId}", "deleteUser", "user:update"),
        new Route("PATCH", "/roles/{roleId}", "updateRoleStatus", "role:update"),
        new Route("GET", "/users/{userId}/authorization", "getUserAuthorization", "assignment:view"),
        new Route("GET", "/me/application-access", "getMyApplicationAccess", null));
    for (Route route : routes) {
      register(center, route);
    }
  }

  /** 每个应用拥有一个独立的登录权。 */
  private Permission addLoginPermission(BusinessApplication application) {
    return permissions.findByApplicationIdOrderByIdAsc(application.getId()).stream()
        .filter(permission -> LOGIN_CODE.equals(permission.getCode())).findFirst()
        .orElseGet(() -> addPermission(application, "登录应用", LOGIN_CODE, LOGIN));
  }

  /** 为预置管理角色补齐权限中心启动所需许可。 */
  private void grant(Role role, Permission permission) {
    if (!grants.existsById(new RolePermission.Key(role.getId(), permission.getId()))) {
      if (role.getPermissionSetMac() != null) {
        integrity.verifyRole(role, grants.findByRoleIdOrderByPermissionIdAsc(role.getId()).stream()
            .map(RolePermission::getPermissionId).toList());
      }
      RolePermission grant = new RolePermission();
      grant.setRoleId(role.getId());
      grant.setPermissionId(permission.getId());
      grants.save(grant);
      integrity.signRole(role);
    }
  }

  private Permission addPermission(BusinessApplication application, String name, String code, String type) {
    Permission permission = new Permission();
    permission.setApplicationId(application.getId());
    permission.setName(name);
    permission.setCode(code);
    permission.setType(type);
    return permissions.save(permission);
  }

  private void register(BusinessApplication center, Route route) {
    String path = "/api/v1" + route.path();
    Api api = apis.findByApplicationIdAndHttpMethodAndPath(center.getId(), route.method(), path)
        .orElseGet(() -> {
          Api entry = new Api();
          entry.setApplicationId(center.getId());
          entry.setOperationId(route.operation());
          entry.setHttpMethod(route.method());
          entry.setPath(path);
          return apis.save(entry);
        });
    if (route.permission() == null) {
      return;
    }
    long permissionId = permissions.findByApplicationIdOrderByIdAsc(center.getId()).stream()
        .filter(permission -> route.permission().equals(permission.getCode())).findFirst().orElseThrow().getId();
    if (!apiPermissions.existsById(new ApiPermission.Key(permissionId, api.getId()))) {
      ApiPermission link = new ApiPermission();
      link.setApiId(api.getId());
      link.setPermissionId(permissionId);
      apiPermissions.save(link);
    }
  }

  /** 新增管理路由及其权限编码。 */
  private record Route(String method, String path, String operation, String permission) {}
}
