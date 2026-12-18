package com.rbac2.unified.service.ddd.application.permission;

import com.rbac2.unified.service.ddd.domain.model.Api;
import com.rbac2.unified.service.ddd.domain.model.AuthorizationConstraints;
import com.rbac2.unified.service.ddd.domain.model.Permission;
import com.rbac2.unified.service.ddd.domain.model.PermissionCatalog;
import com.rbac2.unified.service.ddd.domain.repository.ApiRepository;
import com.rbac2.unified.service.ddd.domain.repository.AuthorizationRuleRepository;
import com.rbac2.unified.service.ddd.domain.repository.BusinessApplicationRepository;
import com.rbac2.unified.service.ddd.domain.repository.PermissionRepository;
import com.rbac2.unified.service.ddd.domain.repository.RoleRepository;
import com.rbac2.unified.service.port.common.Authorization;
import com.rbac2.unified.service.port.common.ResourceStatus;
import com.rbac2.unified.service.port.constraint.TargetType;
import com.rbac2.unified.service.port.error.BusinessException;
import com.rbac2.unified.service.port.permission.PermissionUseCase;
import com.rbac2.unified.service.port.permission.command.ConfigurePermissionCommand;
import com.rbac2.unified.service.port.permission.result.PermissionResult;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import lombok.RequiredArgsConstructor;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** 维护权限及所属菜单，通过接口聚合更新双向查询所需的关联。 */
@Service
@Transactional(readOnly = true)
@RequiredArgsConstructor
@ConditionalOnProperty(name = "app.backend-strategy", havingValue = "ddd")
public class PermissionApplicationService implements PermissionUseCase {

  private final Authorization authorization;
  private final BusinessApplicationRepository applications;
  private final PermissionRepository permissions;
  private final ApiRepository apis;
  private final AuthorizationRuleRepository rules;
  private final RoleRepository roles;
  private final AuthorizationConstraints constraints;

  /** 返回指定应用的权限树节点和关联接口标识。 */
  @Override
  public List<PermissionResult> listPermissions(Long applicationId) {
    if (!authorization.canAccessApi("listPermissions")) {
      throw BusinessException.forbidden("无权执行该操作");
    }
    requireApplication(applicationId);
    Map<Long, List<Long>> links = new HashMap<>();
    for (Api api : apis.findByApplicationId(applicationId)) {
      for (Long id : api.getPermissionIds()) {
        links.computeIfAbsent(id, key -> new ArrayList<>()).add(api.getId());
      }
    }
    return permissions.findByApplicationId(applicationId).stream()
        .map(p -> toResult(p, links.getOrDefault(p.getId(), List.of()))).toList();
  }

  /** 查询应用内权限详情。 */
  @Override
  public PermissionResult getPermission(Long applicationId, Long permissionId) {
    if (!authorization.canAccessApi("getPermission")) {
      throw BusinessException.forbidden("无权执行该操作");
    }
    return toResult(requirePermission(applicationId, permissionId));
  }

  /** 创建权限并同步接口关联，新权限尚未授予任何角色。 */
  @Override
  @Transactional
  public PermissionResult createPermission(Long applicationId, ConfigurePermissionCommand command) {
    if (!authorization.canAccessApi("createPermission")) {
      throw BusinessException.forbidden("无权执行该操作");
    }
    requireApplication(applicationId);
    requireAvailable(applicationId, command.code(), null);
    Permission permission = Permission.create(applicationId, command.name(), command.code(),
        command.type(), menu(applicationId, command.parentId()));
    return savePermission(permission, command.apiIds());
  }

  /** 修改权限，所属菜单发生变化时重新检查已有授权。 */
  @Override
  @Transactional
  public PermissionResult updatePermission(Long applicationId, Long permissionId, ConfigurePermissionCommand command) {
    if (!authorization.canAccessApi("updatePermission")) {
      throw BusinessException.forbidden("无权执行该操作");
    }
    Permission permission = requirePermission(applicationId, permissionId);
    requireAvailable(applicationId, command.code(), permissionId);
    Long previousMenu = permission.getParentId();
    permission.update(command.name(), command.code(), command.type(),
        menu(applicationId, command.parentId()), permissions.hasButtons(permissionId));
    PermissionResult result = savePermission(permission, command.apiIds());
    if (!Objects.equals(previousMenu, permission.getParentId())) {
      checkRolePermissions();
    }
    return result;
  }

  /** 校验启停后的有效权限。 */
  @Override
  @Transactional
  public PermissionResult changePermissionStatus(Long applicationId, Long permissionId, ResourceStatus status) {
    if (!authorization.canAccessApi("changePermissionStatus")) {
      throw BusinessException.forbidden("无权执行该操作");
    }
    Permission permission = requirePermission(applicationId, permissionId);
    permission.changeStatus(status);
    Permission saved = permissions.save(permission);
    checkRolePermissions();
    return toResult(saved);
  }

  /** 汇集引用情况，由权限聚合判断能否删除。 */
  @Override
  @Transactional
  public void deletePermission(Long applicationId, Long permissionId) {
    if (!authorization.canAccessApi("deletePermission")) {
      throw BusinessException.forbidden("无权执行该操作");
    }
    Permission permission = requirePermission(applicationId, permissionId);
    permission.requireDeletable(permissions.hasRoles(permissionId), permissions.hasApis(permissionId),
        rules.references(TargetType.RP, permissionId), permissions.hasButtons(permissionId));
    permissions.delete(permission);
  }

  /** 读取刚保存的权限配置，校验所有受影响的角色。 */
  private void checkRolePermissions() {
    PermissionCatalog catalog = PermissionCatalog.forApplications(permissions.findAll(), applications.findAll());
    constraints.requireValidRolePermissions(rules.findAll(), roles.findAll(), catalog);
  }

  /** 写入前确认所有接口存在且属于同一应用，取得权限编号后仅修改有变化的关联。 */
  private PermissionResult savePermission(Permission permission, List<Long> desired) {
    Map<Long, Api> additions = new HashMap<>();
    for (Long id : desired) {
      additions.put(id, apis.findById(id).orElseThrow(() -> BusinessException.notFound("接口不存在")));
    }
    additions.values().forEach(api -> api.requireCanLink(permission));
    List<Api> previous = permission.getId() == null ? List.of() : apis.findByPermissionId(permission.getId());
    Permission saved = permissions.save(permission);
    for (Api api : previous) {
      if (additions.remove(api.getId()) == null) {
        api.unlinkPermission(saved.getId());
        apis.save(api);
      }
    }
    for (Api api : additions.values()) {
      api.linkPermission(saved);
      apis.save(api);
    }
    return toResult(saved, desired);
  }

  private Permission menu(Long applicationId, Long id) {
    return id == null ? null : requirePermission(applicationId, id);
  }

  private void requireAvailable(Long appId, String code, Long exceptId) {
    if (permissions.findByApplicationIdAndCode(appId, code)
        .filter(other -> !other.getId().equals(exceptId)).isPresent()) {
      throw BusinessException.conflict("应用内权限标识已存在");
    }
  }

  private void requireApplication(Long id) {
    applications.findById(id).orElseThrow(() -> BusinessException.notFound("应用不存在"));
  }

  private Permission requirePermission(Long appId, Long id) {
    return permissions.findById(id).filter(p -> p.belongsTo(appId))
        .orElseThrow(() -> BusinessException.notFound("权限不存在"));
  }

  private PermissionResult toResult(Permission permission) {
    List<Long> ids = apis.findByPermissionId(permission.getId()).stream().map(Api::getId).toList();
    return toResult(permission, ids);
  }

  private PermissionResult toResult(Permission p, List<Long> apiIds) {
    return new PermissionResult(p.getId(), p.getStatus(), p.getApplicationId(), p.getName(),
        p.getCode(), p.getType(), p.getParentId(), apiIds.stream().sorted().toList());
  }
}
