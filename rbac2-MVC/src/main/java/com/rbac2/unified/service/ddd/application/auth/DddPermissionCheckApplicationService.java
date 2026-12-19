package com.rbac2.unified.service.ddd.application.auth;

import com.rbac2.unified.service.ddd.domain.model.Api;
import com.rbac2.unified.service.ddd.domain.model.BusinessApplication;
import com.rbac2.unified.service.ddd.domain.model.Permission;
import com.rbac2.unified.service.ddd.domain.model.PermissionCatalog;
import com.rbac2.unified.service.ddd.domain.model.RoleHierarchy;
import com.rbac2.unified.service.ddd.domain.model.User;
import com.rbac2.unified.service.ddd.domain.repository.ApiRepository;
import com.rbac2.unified.service.ddd.domain.repository.BusinessApplicationRepository;
import com.rbac2.unified.service.ddd.domain.repository.PermissionRepository;
import com.rbac2.unified.service.ddd.domain.repository.RoleRepository;
import com.rbac2.unified.service.ddd.domain.repository.UserRepository;
import com.rbac2.unified.service.port.auth.PermissionCheckUseCase;
import com.rbac2.unified.service.port.auth.result.IdentityCurrentUserResult;
import com.rbac2.unified.service.port.common.CurrentIdentityGateway;
import com.rbac2.unified.service.port.error.BusinessException;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import lombok.RequiredArgsConstructor;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** 按可信会话所属应用查询当前身份和实时访问资格。 */
@Service
@Transactional(readOnly = true)
@RequiredArgsConstructor
@ConditionalOnProperty(name = "app.backend-strategy", havingValue = "ddd")
public class DddPermissionCheckApplicationService implements PermissionCheckUseCase {

  private final CurrentIdentityGateway identity;
  private final UserRepository users;
  private final BusinessApplicationRepository applications;
  private final ApiRepository apis;
  private final RoleRepository roles;
  private final PermissionRepository permissions;

  /** 返回当前用户的统一身份、有效角色和应用内权限。 */
  @Override
  public IdentityCurrentUserResult getIdentityCurrentUser() {
    User user = currentUser();
    BusinessApplication app = currentApplication();
    RoleHierarchy hierarchy = new RoleHierarchy(roles.findAll());
    PermissionCatalog catalog = applicationPermissions(app);
    List<String> roleNames = hierarchy.assignments(user).stream()
        .filter(RoleHierarchy.Assignment::effective)
        .map(item -> hierarchy.require(item.id()).getName()).distinct().toList();
    List<String> codes = user.effectivePermissions(app, hierarchy, catalog).stream().sorted()
        .map(id -> catalog.require(id).getCode()).toList();
    return new IdentityCurrentUserResult(user.getId().toString(), roleNames, codes,
        user.getUsername(), user.getName());
  }

  /** 检查当前应用的菜单或按钮权限。 */
  @Override
  public boolean checkIdentityPermission(String permission) {
    User user = currentUser();
    BusinessApplication app = currentApplication();
    Permission target = permissions.findByApplicationIdAndCode(app.getId(), permission).orElse(null);
    if (target == null) {
      return false;
    }
    List<Permission> items = new ArrayList<>();
    items.add(target);
    if (target.getParentId() != null) {
      permissions.findById(target.getParentId()).ifPresent(items::add);
    }
    PermissionCatalog catalog = PermissionCatalog.forApplications(items, List.of(app));
    return user.hasPermission(app, permission, new RoleHierarchy(roles.findAll()), catalog);
  }

  /** 列出当前用户有权调用的接口标识。 */
  @Override
  public List<String> listApiAuthorities() {
    User user = currentUser();
    BusinessApplication app = currentApplication();
    RoleHierarchy hierarchy = new RoleHierarchy(roles.findAll());
    Set<Long> effective = user.effectivePermissions(app, hierarchy, applicationPermissions(app));
    return apis.findByApplicationId(app.getId()).stream()
        .filter(api -> api.allows(app.getId(), effective))
        .map(Api::getOperationId).sorted().toList();
  }

  /** 由接口根据用户在当前应用的有效权限判断访问资格。 */
  @Override
  public boolean getApiAuthority(String operationId) {
    User user = currentUser();
    BusinessApplication app = currentApplication();
    Api api = apis.findByApplicationIdAndOperationId(app.getId(), operationId).orElse(null);
    if (api == null) {
      return false;
    }
    RoleHierarchy hierarchy = new RoleHierarchy(roles.findAll());
    Set<Long> effective = user.effectivePermissions(app, hierarchy, applicationPermissions(app));
    return api.allows(app.getId(), effective);
  }

  private PermissionCatalog applicationPermissions(BusinessApplication app) {
    return PermissionCatalog.forApplications(permissions.findByApplicationId(app.getId()), List.of(app));
  }

  private User currentUser() {
    return users.findById(identity.currentIdentity().userId())
        .orElseThrow(() -> BusinessException.unauthenticated("用户不存在"));
  }

  private BusinessApplication currentApplication() {
    return applications.findByCode(identity.currentIdentity().applicationCode())
        .orElseThrow(() -> BusinessException.unauthenticated("应用不存在"));
  }
}
