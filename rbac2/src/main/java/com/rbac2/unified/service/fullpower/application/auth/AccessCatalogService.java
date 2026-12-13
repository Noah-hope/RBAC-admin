package com.rbac2.unified.service.fullpower.application.auth;

import com.rbac2.unified.service.fullpower.domain.collaboration.AccountAccessDependencies;
import com.rbac2.unified.service.fullpower.domain.gateway.AccessDirectory;
import com.rbac2.unified.service.fullpower.domain.model.AccountAccess;
import com.rbac2.unified.service.fullpower.domain.model.AccountAccess.App;
import com.rbac2.unified.service.fullpower.domain.model.AccountAccess.Current;
import com.rbac2.unified.service.fullpower.domain.model.AccountAccess.Personal;
import com.rbac2.unified.service.fullpower.domain.model.AccountAccess.Preview;
import com.rbac2.unified.service.fullpower.domain.model.AccountAccess.Routes;
import com.rbac2.unified.service.fullpower.domain.model.Permission;
import com.rbac2.unified.service.fullpower.domain.model.RoleHierarchy;
import com.rbac2.unified.service.fullpower.domain.repository.RoleRepository;
import com.rbac2.unified.service.port.auth.gateway.AuthorizationCache;
import com.rbac2.unified.service.port.auth.query.ApplicationAccessQuery;
import com.rbac2.unified.service.port.auth.result.ApplicationAccessResult;
import com.rbac2.unified.service.port.auth.result.ApplicationAccessResult.ApiOption;
import com.rbac2.unified.service.port.auth.result.CurrentUserResult;
import com.rbac2.unified.service.port.permission.result.AuthorizationResult;
import com.rbac2.unified.service.port.permission.result.MyApplicationPermissionsResult;
import com.rbac2.unified.service.port.permission.result.MyMenuResult;
import com.rbac2.unified.service.port.permission.result.MyPermissionRefResult;
import com.rbac2.unified.service.port.permission.result.MyPermissionsResult;
import com.rbac2.unified.service.port.shared.result.ApiCheckResult;
import com.rbac2.unified.service.port.shared.result.PageResult;
import com.rbac2.unified.service.port.shared.result.PermissionCheckResult;
import com.rbac2.unified.service.port.shared.result.RoleRefResult;
import com.rbac2.unified.service.shared.SessionUser;
import java.util.Collection;
import java.util.List;
import lombok.RequiredArgsConstructor;
import org.springframework.context.annotation.Profile;
import org.springframework.stereotype.Service;

/** 为单次授权查询装配账户和角色图。 */
@Service
@Profile("fullpower")
@RequiredArgsConstructor
public class AccessCatalogService {
  private final AccessDirectory directory;
  private final RoleRepository roles;
  private final AuthorizationCache cache;

  /** 加载本次鉴权的角色快照和直接角色。 */
  public AccountAccess access(long user) {
    return AccountAccess.create(user, new AccountAccessDependencies(directory, roles, cache));
  }

  /** 映射权限检查。 */
  public PermissionCheckResult toResult(boolean allowed) {
    return new PermissionCheckResult(allowed);
  }

  /** 映射接口检查。 */
  public ApiCheckResult toResult(String operation, boolean allowed) {
    return new ApiCheckResult(operation, allowed);
  }

  /** 映射当前账户信息。 */
  public CurrentUserResult toResult(SessionUser actor, Current current) {
    return new CurrentUserResult(Long.toString(actor.id()), current.roles(), current.permissions(),
        actor.name(), actor.username(), actor.id(), actor.departmentId(), actor.managementRole());
  }

  /** 映射应用准入和接口选择页。 */
  public ApplicationAccessResult toResult(Preview preview, ApplicationAccessQuery query) {
    Routes routes = preview.routes();
    PageResult<ApiOption> page = routes == null ? null : new PageResult<>(routes.items().stream()
        .map(route -> new ApiOption(route.operation(), route.method())).toList(),
        query.page(), query.pageSize(), routes.total());
    return new ApplicationAccessResult(preview.code(), preview.login(), page, preview.operation(), preview.allowed());
  }

  /** 映射个人应用菜单和权限来源。 */
  public MyPermissionsResult toResult(Personal personal, AuthorizationResult authorization) {
    RoleHierarchy graph = personal.authorization().graph();
    List<MyApplicationPermissionsResult> apps = personal.applications().stream().map(item -> {
      App app = item.app();
      List<MyMenuResult> menus = item.menus().stream().map(group -> {
        Permission menu = group.permission();
        return new MyMenuResult(menu.id(), menu.name(), menu.code(), references(graph, personal.sources(menu.id())),
            group.buttons().stream().map(button -> new MyPermissionRefResult(button.id(), button.name(),
                button.code(), references(graph, personal.sources(button.id())))).toList());
      }).toList();
      return new MyApplicationPermissionsResult(app.id(), app.name(), app.code(), menus);
    }).toList();
    return new MyPermissionsResult(references(graph, personal.businessRoles()), apps,
        authorization);
  }

  private List<RoleRefResult> references(RoleHierarchy graph, Collection<Long> ids) {
    return ids.stream().sorted().map(id -> new RoleRefResult(id, graph.require(id).name())).toList();
  }
}
