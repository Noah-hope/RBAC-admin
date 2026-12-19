package com.rbac2.unified.service.fullpower.application.permission;

import com.rbac2.unified.service.fullpower.domain.collaboration.PermissionDependencies;
import com.rbac2.unified.service.fullpower.domain.model.Api;
import com.rbac2.unified.service.fullpower.domain.model.Permission;
import com.rbac2.unified.service.port.error.BusinessException;
import com.rbac2.unified.service.port.permission.command.ConfigurePermissionCommand;
import com.rbac2.unified.service.port.permission.result.PermissionResult;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import lombok.RequiredArgsConstructor;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Service;

/** 加载权限聚合，查询应用内权限树和关联接口。 */
@Service
@RequiredArgsConstructor
@ConditionalOnProperty(name = "app.backend-strategy", havingValue = "fullpower")
public class PermissionCatalogService {

  private final PermissionDependencies dependencies;

  /** 查询权限详情，向调用方返回只读结果。 */
  public PermissionResult getPermission(Long applicationId, Long permissionId) {
    return toResult(load(applicationId, permissionId));
  }

  /** 加载所属应用内的权限并装配协作者。 */
  public Permission load(Long applicationId, Long permissionId) {
    return dependencies.permissions().findById(permissionId)
        .filter(item -> item.belongsTo(applicationId))
        .orElseThrow(() -> BusinessException.notFound("权限不存在"))
        .attach(dependencies);
  }

  /** 先确认应用和标识可用，再为新权限准备所属菜单。 */
  public Permission createPermission(Long applicationId, ConfigurePermissionCommand command) {
    requireApplication(applicationId);
    if (dependencies.permissions().findByApplicationIdAndCode(applicationId, command.code()).isPresent()) {
      throw BusinessException.conflict("应用内权限标识已存在");
    }
    Permission menu = command.parentId() == null ? null : dependencies.permissions().findById(command.parentId())
        .orElseThrow(() -> BusinessException.notFound("权限不存在"));
    Permission permission = Permission.create(applicationId, command.name(), command.code(), command.type(), menu);
    return permission.attach(dependencies).saveWithApis(command.apiIds());
  }

  /** 确认目标应用存在。 */
  private void requireApplication(Long applicationId) {
    dependencies.applications().findById(applicationId).orElseThrow(() -> BusinessException.notFound("应用不存在"));
  }

  /** 组装权限树节点与接口标识。 */
  public List<PermissionResult> listPermissions(Long applicationId) {
    requireApplication(applicationId);
    Map<Long, List<Long>> links = new HashMap<>();
    for (Api api : dependencies.apis().findByApplicationId(applicationId)) {
      for (Long id : api.getPermissionIds()) {
        links.computeIfAbsent(id, key -> new ArrayList<>()).add(api.getId());
      }
    }
    return dependencies.permissions().findByApplicationId(applicationId).stream()
        .map(p -> toResult(p, links.getOrDefault(p.getId(), List.of()))).toList();
  }

  /** 返回当前关联的接口。 */
  public PermissionResult toResult(Permission permission) {
    List<Long> ids = dependencies.apis().findByPermissionId(permission.getId()).stream().map(Api::getId).toList();
    return toResult(permission, ids);
  }

  private PermissionResult toResult(Permission p, List<Long> apiIds) {
    return new PermissionResult(p.getId(), p.getStatus(), p.getApplicationId(), p.getName(),
        p.getCode(), p.getType(), p.getParentId(), apiIds.stream().sorted().toList());
  }
}
