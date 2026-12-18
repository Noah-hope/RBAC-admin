package com.rbac2.unified.service.ddd.application.role;

import com.rbac2.unified.service.ddd.domain.model.Api;
import com.rbac2.unified.service.ddd.domain.model.AuthorizationConstraints;
import com.rbac2.unified.service.ddd.domain.model.AuthorizationRule;
import com.rbac2.unified.service.ddd.domain.model.BusinessApplication;
import com.rbac2.unified.service.ddd.domain.model.PermissionCatalog;
import com.rbac2.unified.service.ddd.domain.model.Role;
import com.rbac2.unified.service.ddd.domain.model.RoleHierarchy;
import com.rbac2.unified.service.ddd.domain.model.RoleHierarchy.EffectivePermission;
import com.rbac2.unified.service.ddd.domain.model.User;
import com.rbac2.unified.service.ddd.domain.repository.ApiRepository;
import com.rbac2.unified.service.ddd.domain.repository.AuthorizationRuleRepository;
import com.rbac2.unified.service.ddd.domain.repository.BusinessApplicationRepository;
import com.rbac2.unified.service.ddd.domain.repository.PermissionRepository;
import com.rbac2.unified.service.ddd.domain.repository.RoleRepository;
import com.rbac2.unified.service.ddd.domain.repository.UserRepository;
import com.rbac2.unified.service.port.common.Authorization;
import com.rbac2.unified.service.port.common.PageResult;
import com.rbac2.unified.service.port.common.ResourceStatus;
import com.rbac2.unified.service.port.constraint.TargetType;
import com.rbac2.unified.service.port.error.BusinessException;
import com.rbac2.unified.service.port.role.RoleUseCase;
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
import org.springframework.transaction.annotation.Transactional;

/** 编排角色配置、继承关系变更和授权查询。 */
@Service
@Transactional(readOnly = true)
@RequiredArgsConstructor
@ConditionalOnProperty(name = "app.backend-strategy", havingValue = "ddd")
public class RoleApplicationService implements RoleUseCase {

  private final Authorization authorization;
  private final RoleRepository roles;
  private final AuthorizationRuleRepository rules;
  private final UserRepository users;
  private final BusinessApplicationRepository applications;
  private final PermissionRepository permissions;
  private final ApiRepository apis;
  private final AuthorizationConstraints constraints;

  /** 按名称、描述和状态查询角色。 */
  @Override
  public PageResult<RoleResult> listRoles(ListRolesQuery filter) {
    if (!authorization.canAccessApi("listRoles")) {
      throw BusinessException.forbidden("无权执行该操作");
    }
    String keyword = Objects.toString(filter.keyword(), "").toLowerCase(Locale.ROOT);
    List<Role> matches = roles.findAll().stream()
        .filter(role -> filter.status() == null || role.getStatus() == filter.status())
        .filter(role -> role.getName().toLowerCase(Locale.ROOT).contains(keyword)
            || Objects.toString(role.getDescription(), "").toLowerCase(Locale.ROOT).contains(keyword))
        .sorted(Comparator.comparing(Role::getId)).toList();
    long offset = Math.min(filter.page() - 1, matches.size()) * filter.pageSize();
    List<RoleResult> items = matches.stream().skip(offset).limit(filter.pageSize())
        .map(this::toResult).toList();
    return new PageResult<>(filter.page(), filter.pageSize(), matches.size(), items);
  }

  /** 查询角色及直接配置。 */
  @Override
  public RoleResult getRole(Long id) {
    if (!authorization.canAccessApi("getRole")) {
      throw BusinessException.forbidden("无权执行该操作");
    }
    return toResult(requireRole(id));
  }

  /** 新增角色并配置父角色与直接权限。 */
  @Override
  @Transactional
  public RoleResult createRole(ConfigureRoleCommand command) {
    if (!authorization.canAccessApi("createRole")) {
      throw BusinessException.forbidden("无权执行该操作");
    }
    return configureAndSave(Role.create(command.name(), command.description()), command);
  }

  /** 整体修改角色资料、继承关系和直接权限。 */
  @Override
  @Transactional
  public RoleResult updateRole(Long id, ConfigureRoleCommand command) {
    if (!authorization.canAccessApi("updateRole")) {
      throw BusinessException.forbidden("无权执行该操作");
    }
    Role role = requireRole(id);
    role.updateBasicInfo(command.name(), command.description());
    return configureAndSave(role, command);
  }

  /** 启停角色后检查两类授权关系。 */
  @Override
  @Transactional
  public RoleResult changeRoleStatus(Long id, ResourceStatus status) {
    if (!authorization.canAccessApi("changeRoleStatus")) {
      throw BusinessException.forbidden("无权执行该操作");
    }
    Role role = requireRole(id);
    role.changeStatus(status);
    PermissionCatalog catalog = PermissionCatalog.forApplications(permissions.findAll(), applications.findAll());
    return saveRole(role, catalog);
  }

  /** 查询角色的权限与全部来源。 */
  @Override
  public RoleAuthorizationResult getRoleAuthorization(Long id, Long applicationId) {
    if (!authorization.canAccessApi("getRoleAuthorization")) {
      throw BusinessException.forbidden("无权执行该操作");
    }
    RoleHierarchy hierarchy = new RoleHierarchy(roles.findAll());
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

  /** 检查用户、上下级角色及约束引用后删除。 */
  @Override
  @Transactional
  public void deleteRole(Long id) {
    if (!authorization.canAccessApi("deleteRole")) {
      throw BusinessException.forbidden("无权执行该操作");
    }
    Role role = requireRole(id);
    role.requireDeletable(roles.hasUsers(id), roles.hasChildren(id), rules.references(TargetType.UR, id));
    roles.delete(role);
  }

  /** 提供角色图与权限目录，聚合校验继承关系和引用。 */
  private RoleResult configureAndSave(Role role, ConfigureRoleCommand command) {
    if (roles.findByName(role.getName()).filter(other -> !other.getId().equals(role.getId())).isPresent()) {
      throw BusinessException.conflict("角色名称已存在");
    }
    RoleHierarchy hierarchy = new RoleHierarchy(roles.findAll());
    role.configureParents(Set.copyOf(command.parentRoleIds()), hierarchy);
    PermissionCatalog catalog = PermissionCatalog.forApplications(permissions.findAll(), applications.findAll());
    role.configurePermissions(Set.copyOf(command.permissionIds()), catalog);
    return saveRole(role, catalog);
  }

  /** 用事务内保存后的完整关系校验，违规时一并回滚。 */
  private RoleResult saveRole(Role role, PermissionCatalog catalog) {
    Role saved = roles.save(role);
    List<AuthorizationRule> all = rules.findAll();
    boolean checkUsers = all.stream().anyMatch(rule -> rule.isActive() && rule.getTargetType() == TargetType.UR);
    List<User> accounts = checkUsers ? users.findAll() : List.of();
    constraints.requireValid(all, accounts, roles.findAll(), catalog);
    return toResult(saved);
  }

  private Role requireRole(Long id) {
    return roles.findById(id).orElseThrow(() -> BusinessException.notFound("角色不存在"));
  }

  private RoleResult toResult(Role role) {
    return new RoleResult(role.getId(), role.getStatus(), role.getName(), role.getDescription(),
        role.getParentIds().stream().sorted().toList(), role.getPermissionIds().stream().sorted().toList());
  }
}
