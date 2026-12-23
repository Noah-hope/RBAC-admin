package com.rbac2.unified.service.fullpower.domain.model;

import com.rbac2.unified.service.fullpower.domain.collaboration.ApiDependencies;
import com.rbac2.unified.service.port.common.RequestMethod;
import com.rbac2.unified.service.port.error.BusinessException;
import java.util.Collection;
import java.util.Collections;
import java.util.HashSet;
import java.util.Locale;
import java.util.Set;
import lombok.AccessLevel;
import lombok.AllArgsConstructor;
import lombok.Getter;

/** 接口聚合根。 */
@Getter
@AllArgsConstructor(access = AccessLevel.PRIVATE)
public final class Api {
  private final Long id;
  private final Long applicationId;
  private String operationId;
  private RequestMethod httpMethod;
  private String path;
  private Set<Long> permissionIds;

  @Getter(AccessLevel.NONE)
  private transient ApiDependencies dependencies;

  /** 装配本次操作需要的仓储与授权能力。 */
  public Api attach(ApiDependencies dependencies) {
    this.dependencies = dependencies;
    return this;
  }

  /** 从持久化状态恢复。 */
  public static Api restore(
      Long id,
      Long applicationId,
      String operationId,
      RequestMethod httpMethod,
      String path,
      Set<Long> permissionIds) {
    return new Api(
        id, applicationId, operationId, httpMethod, path, Set.copyOf(permissionIds), null);
  }

  /** 登记接口，允许暂未关联权限。 */
  public static Api register(Long appId, String operationId, RequestMethod method, String path) {
    return restore(null, appId, operationId, method, path, Set.of());
  }

  /** 按请求方法和关联权限筛选，关键字忽略大小写匹配接口标识或路径。 */
  public boolean matchesQuery(RequestMethod requestedMethod, Long permissionId, String keyword) {
    if (requestedMethod != null && httpMethod != requestedMethod) {
      return false;
    }
    if (permissionId != null && !permissionIds.contains(permissionId)) {
      return false;
    }
    if (keyword == null || keyword.isEmpty()) {
      return true;
    }
    String normalized = keyword.toLowerCase(Locale.ROOT);
    return operationId.toLowerCase(Locale.ROOT).contains(normalized)
        || path.toLowerCase(Locale.ROOT).contains(normalized);
  }

  /** 更改接口标识和路由。 */
  public void update(String operationId, RequestMethod method, String path) {
    this.operationId = operationId;
    this.httpMethod = method;
    this.path = path;
  }

  /** 同一应用内接口标识和请求方法与路径的组合各自唯一，编辑时排除自身。 */
  public void requireUniqueAmong(Collection<Api> apis) {
    for (Api other : apis) {
      if (!other.belongsTo(applicationId) || other == this || (id != null && id.equals(other.id))) {
        continue;
      }
      boolean sameRoute = httpMethod == other.httpMethod && path.equals(other.path);
      if (operationId.equals(other.operationId) || sameRoute) {
        throw BusinessException.conflict("接口标识或请求方法与路径组合重复");
      }
    }
  }

  /** 仅允许关联所属应用的权限。 */
  public void configurePermissions(Set<Long> ids, PermissionCatalog catalog) {
    catalog.ensureAllExist(ids);
    for (Long permissionId : ids) {
      requireCanLink(catalog.require(permissionId));
    }
    permissionIds = Set.copyOf(ids);
  }

  /** 新权限尚未分配标识时也能检查应用归属。 */
  public void requireCanLink(Permission permission) {
    if (!permission.belongsTo(applicationId)) {
      throw BusinessException.conflict("接口只能关联本应用权限");
    }
  }

  /** 按权限侧指定的完整接口集合更新本接口，返回关联是否实际发生变化。 */
  public boolean synchronizePermission(Permission permission, Set<Long> desiredApiIds) {
    boolean shouldLink = desiredApiIds.contains(id);
    if (shouldLink == permissionIds.contains(permission.getId())) {
      return false;
    }
    if (shouldLink) {
      linkPermission(permission);
    } else {
      unlinkPermission(permission.getId());
    }
    return true;
  }

  /** 从权限侧配置时保留接口原有的其他关联。 */
  public void linkPermission(Permission permission) {
    requireCanLink(permission);
    Set<Long> next = new HashSet<>(permissionIds);
    next.add(permission.getId());
    permissionIds = Set.copyOf(next);
  }

  /** 仅解除指定权限。 */
  public void unlinkPermission(Long permissionId) {
    Set<Long> next = new HashSet<>(permissionIds);
    next.remove(permissionId);
    permissionIds = Set.copyOf(next);
  }

  /** 【GRASP 13.1 信息专家】接口先核对所属应用，再判断自身关联的权限与用户的有效权限是否有交集。 */
  public boolean allows(Long appId, Set<Long> effectivePermissions) {
    return belongsTo(appId) && !Collections.disjoint(permissionIds, effectivePermissions);
  }

  /** 关联未解除时禁止删除。 */
  public void requireDeletable() {
    if (!permissionIds.isEmpty()) {
      throw BusinessException.conflict("请先解除接口权限关联");
    }
  }

  /** 校验所属应用。 */
  public boolean belongsTo(Long appId) {
    return applicationId.equals(appId);
  }

  /** 同时更新接口定义和权限集合。 */
  public Api update(String operationId, RequestMethod method, String path, Set<Long> permissionIds) {
    update(operationId, method, path);
    return saveWithPermissions(permissionIds);
  }

  /** 校验应用内接口标识及路由唯一性，配置权限后保存。 */
  public Api saveWithPermissions(Set<Long> desired) {
    requireUniqueAmong(dependencies.apis().findByApplicationId(applicationId));
    PermissionCatalog catalog = dependencies.permissionCatalogGateway().loadAll();
    configurePermissions(desired, catalog);
    return dependencies.apis().save(this).attach(dependencies);
  }

  /** 解除引用后删除。 */
  public void delete() {
    requireDeletable();
    dependencies.apis().delete(this);
  }
}
