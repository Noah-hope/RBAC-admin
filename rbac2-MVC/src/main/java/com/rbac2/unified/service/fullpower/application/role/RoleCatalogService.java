package com.rbac2.unified.service.fullpower.application.role;

import com.rbac2.unified.service.fullpower.domain.collaboration.RoleDependencies;
import com.rbac2.unified.service.fullpower.domain.model.Api;
import com.rbac2.unified.service.fullpower.domain.model.BusinessApplication;
import com.rbac2.unified.service.fullpower.domain.model.PermissionCatalog;
import com.rbac2.unified.service.fullpower.domain.model.Role;
import com.rbac2.unified.service.fullpower.domain.model.RoleHierarchy.EffectivePermission;
import com.rbac2.unified.service.fullpower.domain.model.RoleHierarchy;
import com.rbac2.unified.service.fullpower.domain.repository.ApiRepository;
import com.rbac2.unified.service.fullpower.domain.repository.BusinessApplicationRepository;
import com.rbac2.unified.service.fullpower.domain.repository.PermissionRepository;
import com.rbac2.unified.service.port.common.PageResult;
import com.rbac2.unified.service.port.error.BusinessException;
import com.rbac2.unified.service.port.role.command.ConfigureRoleCommand;
import com.rbac2.unified.service.port.role.query.ListRolesQuery;
import com.rbac2.unified.service.port.role.result.RoleAuthorizationResult;
import com.rbac2.unified.service.port.role.result.RoleResult;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.function.Function;
import java.util.stream.Collectors;
import lombok.RequiredArgsConstructor;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Service;

/** 装配角色，查询角色列表和授权来源。 */
@Service
@RequiredArgsConstructor
@ConditionalOnProperty(name = "app.backend-strategy", havingValue = "fullpower")
public class RoleCatalogService {

  private final RoleDependencies dependencies;
  private final ApiRepository apis;
  private final BusinessApplicationRepository applications;
  private final PermissionRepository permissions;

  /** 查询角色详情，向调用方返回只读结果。 */
  public RoleResult getRole(Long roleId) {
    return toResult(load(roleId));
  }

  /** 加载角色并装配协作者。 */
  public Role load(Long roleId) {
    return dependencies.roles().findById(roleId)
        .orElseThrow(() -> BusinessException.notFound("角色不存在"))
        .attach(dependencies);
  }

  /** 装配新角色，由角色校验继承与直接授权并保存。 */
  public Role createRole(ConfigureRoleCommand command) {
    Role role = Role.create(command.name(), command.description()).attach(dependencies);
    return role.configureAndSave(Set.copyOf(command.parentRoleIds()), Set.copyOf(command.permissionIds()));
  }

  /** 按角色资料筛选。 */
  public PageResult<RoleResult> listRoles(ListRolesQuery filter) {
    String keyword = Objects.toString(filter.keyword(), "").toLowerCase(Locale.ROOT);
    List<Role> matches = dependencies.roles().findAll().stream()
        .filter(role -> filter.status() == null || role.getStatus() == filter.status())
        .filter(role -> role.getName().toLowerCase(Locale.ROOT).contains(keyword)
            || Objects.toString(role.getDescription(), "").toLowerCase(Locale.ROOT).contains(keyword))
        .sorted(Comparator.comparing(Role::getId)).toList();
    long offset = Math.min(filter.page() - 1, matches.size()) * filter.pageSize();
    List<RoleResult> items = matches.stream().skip(offset).limit(filter.pageSize())
        .map(this::toResult).toList();
    return new PageResult<>(filter.page(), filter.pageSize(), matches.size(), items);
  }

  /** 使用角色图计算直接和继承权限，按应用组装接口与来源路径。 */
  public RoleAuthorizationResult getRoleAuthorization(Long id, Long applicationId) {
    RoleHierarchy hierarchy = new RoleHierarchy(dependencies.roles().findAll());
    hierarchy.require(id);
    Map<Long, BusinessApplication> apps = applications.findAll().stream()
        .collect(Collectors.toMap(BusinessApplication::getId, Function.identity()));
    if (applicationId != null && !apps.containsKey(applicationId)) {
      throw BusinessException.notFound("应用不存在");
    }
    PermissionCatalog catalog = PermissionCatalog.forApplications(permissions.findAll(), apps.values());
    List<EffectivePermission> grants = hierarchy
        .permissionSources(Set.of(id), catalog, true).stream()
        .filter(item -> applicationId == null || catalog.require(item.permissionId()).belongsTo(applicationId))
        .toList();
    List<Api> endpoints = applicationId == null ? apis.findAll() : apis.findByApplicationId(applicationId);
    return new RoleAuthorizationResult(
        PermissionGrantResultMapper.toResults(grants, hierarchy, catalog, apps, endpoints));
  }

  /** 返回直接配置。 */
  public RoleResult toResult(Role role) {
    return new RoleResult(role.getId(), role.getStatus(), role.getName(), role.getDescription(),
        role.getParentIds().stream().sorted().toList(), role.getPermissionIds().stream().sorted().toList());
  }
}
