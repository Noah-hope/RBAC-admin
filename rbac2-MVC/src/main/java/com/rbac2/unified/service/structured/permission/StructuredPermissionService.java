package com.rbac2.unified.service.structured.permission;

import com.rbac2.unified.infrastructure.persistence.entity.ApiEntity;
import com.rbac2.unified.infrastructure.persistence.entity.ApiPermissionEntity;
import com.rbac2.unified.infrastructure.persistence.entity.PermissionEntity;
import com.rbac2.unified.infrastructure.persistence.repository.ApiJpaRepository;
import com.rbac2.unified.infrastructure.persistence.repository.ApiPermissionJpaRepository;
import com.rbac2.unified.infrastructure.persistence.repository.ApplicationJpaRepository;
import com.rbac2.unified.infrastructure.persistence.repository.ConstraintMemberJpaRepository;
import com.rbac2.unified.infrastructure.persistence.repository.PermissionJpaRepository;
import com.rbac2.unified.infrastructure.persistence.repository.RolePermissionJpaRepository;
import com.rbac2.unified.service.port.common.Authorization;
import com.rbac2.unified.service.port.common.ResourceStatus;
import com.rbac2.unified.service.port.constraint.TargetType;
import com.rbac2.unified.service.port.error.BusinessException;
import com.rbac2.unified.service.port.permission.PermissionType;
import com.rbac2.unified.service.port.permission.PermissionUseCase;
import com.rbac2.unified.service.port.permission.command.ConfigurePermissionCommand;
import com.rbac2.unified.service.port.permission.result.PermissionResult;
import com.rbac2.unified.service.structured.constraint.StructuredConstraints;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import lombok.RequiredArgsConstructor;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** 维护应用内菜单、按钮及其关联接口。 */
@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
@ConditionalOnProperty(name = "app.backend-strategy", havingValue = "structured", matchIfMissing = true)
public class StructuredPermissionService implements PermissionUseCase {
  private final Authorization authorization;
  private final PermissionJpaRepository permissions;
  private final ApplicationJpaRepository applications;
  private final ApiPermissionJpaRepository links;
  private final ApiJpaRepository apis;
  private final ConstraintMemberJpaRepository members;
  private final RolePermissionJpaRepository grants;
  private final StructuredConstraints constraints;

  /** 批量加载应用的权限节点及关联接口。 */
  @Override
  public List<PermissionResult> listPermissions(Long applicationId) {
    if (!authorization.canAccessApi("listPermissions")) {
      throw BusinessException.forbidden("无权执行该操作");
    }
    requireApplicationExists(applicationId);
    List<PermissionEntity> items = permissions.findByApplicationId(applicationId);
    Map<Long, List<Long>> byPermission = new HashMap<>();
    links.findByPermissionIdIn(items.stream().map(PermissionEntity::getId).toList()).forEach(link ->
        byPermission.computeIfAbsent(link.getPermissionId(), key -> new ArrayList<>()).add(link.getApiId()));
    return items.stream().map(p -> toResult(p, byPermission.getOrDefault(p.getId(), List.of()))).toList();
  }

  /** 查询指定应用下的权限详情。 */
  @Override
  public PermissionResult getPermission(Long applicationId, Long permissionId) {
    if (!authorization.canAccessApi("getPermission")) {
      throw BusinessException.forbidden("无权执行该操作");
    }
    return toResult(requirePermission(applicationId, permissionId), findLinkedApiIds(permissionId));
  }

  /** 新建菜单或按钮，默认启用。 */
  @Override
  @Transactional
  public PermissionResult createPermission(Long applicationId, ConfigurePermissionCommand command) {
    if (!authorization.canAccessApi("createPermission")) {
      throw BusinessException.forbidden("无权执行该操作");
    }
    requireApplicationExists(applicationId);
    PermissionEntity permission = new PermissionEntity();
    permission.setApplicationId(applicationId);
    permission.setStatus(ResourceStatus.ACTIVE);
    return savePermission(permission, command);
  }

  /** 修改权限配置并全量替换关联接口。 */
  @Override
  @Transactional
  public PermissionResult updatePermission(Long applicationId, Long permissionId, ConfigurePermissionCommand command) {
    if (!authorization.canAccessApi("updatePermission")) {
      throw BusinessException.forbidden("无权执行该操作");
    }
    return savePermission(requirePermission(applicationId, permissionId), command);
  }

  /** 启停权限后按新的有效权限集合校验授权约束。 */
  @Override
  @Transactional
  public PermissionResult changePermissionStatus(Long applicationId, Long permissionId, ResourceStatus status) {
    if (!authorization.canAccessApi("changePermissionStatus")) {
      throw BusinessException.forbidden("无权执行该操作");
    }
    PermissionEntity permission = requirePermission(applicationId, permissionId);
    permission.setStatus(status);
    constraints.validateRolePermissions();
    return toResult(permission, findLinkedApiIds(permissionId));
  }

  /** 仅删除无关联引用且没有下属按钮的权限。 */
  @Override
  @Transactional
  public void deletePermission(Long applicationId, Long permissionId) {
    if (!authorization.canAccessApi("deletePermission")) {
      throw BusinessException.forbidden("无权执行该操作");
    }
    PermissionEntity permission = requirePermission(applicationId, permissionId);
    if (grants.existsByPermissionId(permissionId) || links.existsByPermissionId(permissionId)
        || permissions.existsByParentId(permissionId) || members.existsReference(TargetType.RP, permissionId)) {
      throw BusinessException.conflict("请先解除角色、接口、下属按钮和约束对权限的引用");
    }
    permissions.delete(permission);
  }

  /** 新权限尚未授予角色，只有已有权限的菜单归属变化才影响存量授权。 */
  private PermissionResult savePermission(PermissionEntity permission, ConfigurePermissionCommand command) {
    Long applicationId = permission.getApplicationId();
    if (permissions.findByApplicationIdAndCode(applicationId, command.code())
        .filter(other -> !other.getId().equals(permission.getId())).isPresent()) {
      throw BusinessException.conflict("应用内权限标识已存在");
    }
    validateMenu(permission, command);
    Set<Long> apiIds = Set.copyOf(command.apiIds());
    validateApis(applicationId, apiIds);

    boolean existing = permission.getId() != null;
    boolean menuChanged = existing && !Objects.equals(permission.getParentId(), command.parentId());
    Set<Long> previousApiIds = existing ? Set.copyOf(findLinkedApiIds(permission.getId())) : Set.of();
    permission.setName(command.name());
    permission.setCode(command.code());
    permission.setType(command.type());
    permission.setParentId(command.parentId());
    PermissionEntity saved = permissions.save(permission);
    replaceApiLinks(saved.getId(), previousApiIds, apiIds);
    if (menuChanged) {
      constraints.validateRolePermissions();
    }
    return toResult(saved, command.apiIds());
  }

  /** 校验菜单归属、带下属按钮的菜单类型及登录按钮配置。 */
  private void validateMenu(PermissionEntity permission, ConfigurePermissionCommand command) {
    if (command.parentId() != null && (command.type() != PermissionType.BUTTON
        || command.parentId().equals(permission.getId())
        || requirePermission(permission.getApplicationId(), command.parentId()).getType() != PermissionType.MENU)) {
      throw BusinessException.conflict("按钮只能归属同应用下的菜单");
    }
    if (permission.getId() != null && command.type() == PermissionType.BUTTON
        && permissions.existsByParentId(permission.getId())) {
      throw BusinessException.conflict("菜单下仍有按钮");
    }
    if ("application:login".equals(command.code())
        && (command.type() != PermissionType.BUTTON || command.parentId() != null)) {
      throw BusinessException.conflict("登录权限须为独立按钮");
    }
  }

  /** 所有关联接口均须存在且属于当前应用。 */
  private void validateApis(Long applicationId, Set<Long> apiIds) {
    List<ApiEntity> values = apis.findAllById(apiIds);
    if (values.size() != apiIds.size()) {
      throw BusinessException.notFound("接口不存在");
    }
    if (values.stream().anyMatch(api -> !api.getApplicationId().equals(applicationId))) {
      throw BusinessException.conflict("权限只能关联本应用接口");
    }
  }

  /** 按新旧接口集合的差异增删关联，保留未变化的关联。 */
  private void replaceApiLinks(Long permissionId, Set<Long> before, Set<Long> after) {
    before.stream().filter(apiId -> !after.contains(apiId))
        .forEach(apiId -> links.deleteById(new ApiPermissionEntity.Key(apiId, permissionId)));
    after.stream().filter(apiId -> !before.contains(apiId))
        .forEach(apiId -> links.save(new ApiPermissionEntity(apiId, permissionId)));
  }

  private List<Long> findLinkedApiIds(Long permissionId) {
    return links.findByPermissionIdIn(List.of(permissionId)).stream().map(ApiPermissionEntity::getApiId).toList();
  }

  private void requireApplicationExists(Long applicationId) {
    if (!applications.existsById(applicationId)) {
      throw BusinessException.notFound("应用不存在");
    }
  }

  private PermissionEntity requirePermission(Long applicationId, Long permissionId) {
    return permissions.findById(permissionId).filter(p -> p.getApplicationId().equals(applicationId))
        .orElseThrow(() -> BusinessException.notFound("权限不存在"));
  }

  private PermissionResult toResult(PermissionEntity permission, List<Long> apiIds) {
    return new PermissionResult(permission.getId(), permission.getStatus(), permission.getApplicationId(),
        permission.getName(), permission.getCode(), permission.getType(), permission.getParentId(),
        apiIds.stream().sorted().toList());
  }
}
