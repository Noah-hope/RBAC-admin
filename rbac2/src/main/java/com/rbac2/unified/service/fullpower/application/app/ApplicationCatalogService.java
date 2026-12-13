package com.rbac2.unified.service.fullpower.application.app;

import static com.rbac2.unified.service.shared.ManagementFailure.Reason.NOT_FOUND;

import com.rbac2.unified.service.fullpower.domain.collaboration.ApplicationDependencies;
import com.rbac2.unified.service.fullpower.domain.gateway.AuthorizationChanges;
import com.rbac2.unified.service.fullpower.domain.model.BusinessApplication;
import com.rbac2.unified.service.fullpower.domain.model.BusinessApplication.PermissionView;
import com.rbac2.unified.service.fullpower.domain.model.BusinessApplication.Tree;
import com.rbac2.unified.service.fullpower.domain.model.DomainPage;
import com.rbac2.unified.service.fullpower.domain.model.PermissionDefinition;
import com.rbac2.unified.service.fullpower.domain.model.PermissionType;
import com.rbac2.unified.service.fullpower.domain.repository.ApplicationRepository;
import com.rbac2.unified.service.port.api.result.ApiResult;
import com.rbac2.unified.service.port.app.query.ListApplicationsQuery;
import com.rbac2.unified.service.port.app.result.ApplicationPermissionsResult;
import com.rbac2.unified.service.port.app.result.ApplicationResult;
import com.rbac2.unified.service.port.audit.gateway.OperationLogWriter;
import com.rbac2.unified.service.port.permission.result.AuthorizationResult.Endpoint;
import com.rbac2.unified.service.port.permission.result.MenuNodeResult;
import com.rbac2.unified.service.port.permission.result.PermissionRefResult;
import com.rbac2.unified.service.port.permission.result.PermissionResult;
import com.rbac2.unified.service.port.shared.result.PageResult;
import com.rbac2.unified.service.shared.ManagementFailure;
import java.util.List;
import lombok.RequiredArgsConstructor;
import org.springframework.context.annotation.Profile;
import org.springframework.stereotype.Service;

/** 重建指定应用并装配其权限目录所需的端口。 */
@Service
@Profile("fullpower")
@RequiredArgsConstructor
public class ApplicationCatalogService {
  private final ApplicationRepository applications;
  private final AuthorizationChanges constraints;
  private final OperationLogWriter audit;

  private ApplicationDependencies dependencies() {
    return new ApplicationDependencies(applications, constraints, audit);
  }

  /** 分页读取应用。 */
  public PageResult<ApplicationResult> list(ListApplicationsQuery query) {
    DomainPage<BusinessApplication> page = applications.list(query.page(), query.pageSize());
    return new PageResult<>(page.items().stream().map(this::toResult).toList(),
        query.page(), query.pageSize(), page.total());
  }

  /** 为新应用装配端口。 */
  public BusinessApplication draft(String name, String code) {
    return BusinessApplication.create(name, code, dependencies());
  }

  /** 在锁内加载即将修改的应用。 */
  public BusinessApplication forChange(long id) {
    constraints.lockChanges();
    return load(id, "应用不存在。");
  }

  /** 按当前资源返回对应的缺失提示。 */
  public BusinessApplication load(long id, String missing) {
    return applications.find(id).orElseThrow(() -> new ManagementFailure(NOT_FOUND, missing)).attach(dependencies());
  }

  /** 映射菜单、按钮和固定登录入口。 */
  public ApplicationPermissionsResult toResult(long id, Tree tree) {
    return new ApplicationPermissionsResult(id, tree.app().name(), tree.menus().stream().map(menu -> {
      PermissionView item = menu.permission();
      return new MenuNodeResult(item.permission().id(), item.permission().name(), item.permission().code(),
          menu.buttons().stream().map(this::permissionRef).toList(), item.permission().status().name(), item.available());
    }).toList(), tree.app().status().name(), tree.login() == null ? null : permissionView(id, tree.login()));
  }

  /** 映射应用标识和启用状态。 */
  public ApplicationResult toResult(BusinessApplication application) {
    return new ApplicationResult(application.id(), application.name(), application.code(), application.status().name());
  }

  private PermissionRefResult permissionRef(PermissionView view) {
    PermissionDefinition permission = view.permission();
    return new PermissionRefResult(permission.id(), permission.name(), permission.code(),
        permission.status().name(), view.available());
  }

  /** 映射权限及其关联接口。 */
  public PermissionResult permissionView(long app, PermissionView view) {
    PermissionDefinition permission = view.permission();
    return new PermissionResult(permission.id(), app, permission.name(), permission.code(), permission.type().name(),
        permission.parentId(), view.routes().stream().map(route -> new ApiResult(
            route.id(), app, route.operationId(), route.method(), route.path(), route.permissionIds())).toList(),
        permission.status().name(), view.available(), permission.login() ? Endpoint.login() : null);
  }

  /** 绑定应用下的新权限。 */
  public PermissionDefinition permission(long app, String name, String code, String type,
      Long parentId, List<Long> apiIds) {
    return PermissionDefinition.create(app, name, code, PermissionType.valueOf(type), parentId, apiIds, dependencies());
  }

  /** 一次加载同一应用的权限，供编辑和可用性计算使用。 */
  public List<PermissionDefinition> permissions(long app) {
    ApplicationDependencies dependencies = dependencies();
    return applications.permissions(app).stream().map(entry -> entry.attach(dependencies)).toList();
  }
}
