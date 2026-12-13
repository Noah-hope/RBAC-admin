package com.rbac2.unified.infrastructure.fullpower.auth;

import com.rbac2.unified.infrastructure.persistence.entity.Api;
import com.rbac2.unified.infrastructure.persistence.entity.ApiPermission;
import com.rbac2.unified.infrastructure.persistence.entity.BusinessApplication;
import com.rbac2.unified.infrastructure.persistence.entity.UserAccount;
import com.rbac2.unified.infrastructure.persistence.entity.UserRole;
import com.rbac2.unified.infrastructure.persistence.mapper.ApiMapper;
import com.rbac2.unified.infrastructure.persistence.mapper.ApiPermissionMapper;
import com.rbac2.unified.infrastructure.persistence.mapper.ApplicationMapper;
import com.rbac2.unified.infrastructure.persistence.mapper.UserMapper;
import com.rbac2.unified.infrastructure.persistence.mapper.UserRoleMapper;
import com.rbac2.unified.infrastructure.security.AuthorizationIntegrity;
import com.rbac2.unified.service.fullpower.domain.gateway.AccessDirectory;
import com.rbac2.unified.service.fullpower.domain.model.AccountAccess.App;
import com.rbac2.unified.service.fullpower.domain.model.AccountAccess.Route;
import com.rbac2.unified.service.fullpower.domain.model.AccountAccess.Routes;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.TreeSet;
import java.util.stream.Collectors;
import lombok.RequiredArgsConstructor;
import org.springframework.context.annotation.Profile;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Repository;

/** 提供已验签的角色关联和共享接口登记。 */
@Repository
@Profile("fullpower")
@RequiredArgsConstructor
public class JpaAccessDirectory implements AccessDirectory {
  private final UserMapper users;
  private final UserRoleMapper roles;
  private final ApplicationMapper applications;
  private final ApiMapper apis;
  private final ApiPermissionMapper links;
  private final AuthorizationIntegrity integrity;

  /** 读取账号直接持有的有效角色。 */
  @Override
  public Set<Long> activeRoles(long id) {
    return users.findById(id).filter(user -> user.getDeletedAt() == null && UserAccount.ACTIVE.equals(user.getStatus()))
        .map(user -> {
          Set<Long> selected = roles.findByUserId(id).stream().map(UserRole::getRoleId)
              .collect(Collectors.toCollection(TreeSet::new));
          integrity.verifyUser(user, selected);
          return selected;
        }).orElseGet(Set::of);
  }

  /** 按编码查找应用。 */
  @Override
  public Optional<App> application(String code) {
    return applications.findByCode(code).map(this::app);
  }

  /** 按标识列出所有应用。 */
  @Override
  public List<App> applications() {
    return applications.findAll(Sort.by("id")).stream().map(this::app).toList();
  }

  /** 按操作标识读取接口及其权限。 */
  @Override
  public Optional<Route> operation(long app, String operation) {
    return apis.findByApplicationIdAndOperationId(app, operation).map(this::route);
  }

  /** 按请求方法和路径定位接口。 */
  @Override
  public Optional<Route> route(long app, String method, String path) {
    return apis.findByApplicationIdAndHttpMethodAndPath(app, method, path).map(this::route);
  }

  /** 按页列出应用接口。 */
  @Override
  public Routes routes(long app, int page, int size) {
    Page<Api> results = apis.search(app, "", PageRequest.of(page - 1, size));
    return new Routes(results.stream().map(api -> new Route(api.getId(), api.getOperationId(), api.getHttpMethod(),
        Set.of())).toList(), results.getTotalElements());
  }

  /** 读取应用定义的角色编码。 */
  @Override
  public List<String> roleCodes(long app, List<Long> ids) {
    return applications.findRoleCodes(app, ids);
  }

  private App app(BusinessApplication row) {
    return new App(row.getId(), row.getName(), row.getCode(), "ACTIVE".equals(row.getStatus()), row.isRoleCodesEnabled());
  }

  private Route route(Api row) {
    return new Route(row.getId(), row.getOperationId(), row.getHttpMethod(),
        links.findByApiId(row.getId()).stream().map(ApiPermission::getPermissionId).collect(Collectors.toSet()));
  }
}
