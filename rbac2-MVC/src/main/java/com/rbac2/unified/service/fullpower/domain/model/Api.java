package com.rbac2.unified.service.fullpower.domain.model;

import com.rbac2.unified.service.fullpower.domain.collaboration.ApiDependencies;
import com.rbac2.unified.service.port.common.RequestMethod;
import com.rbac2.unified.service.port.error.BusinessException;
import java.util.Collection;
import java.util.Collections;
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

  /** 由目录注入本次调用使用的协作者。 */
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
      if (!catalog.require(permissionId).belongsTo(applicationId)) {
        throw BusinessException.conflict("接口只能关联本应用权限");
      }
    }
    permissionIds = Set.copyOf(ids);
  }

  /** 目标应用一致且任一有效权限命中即可访问。 */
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

  /** 校验应用内唯一性后保存，重新装配持久化后的聚合。 */
  public Api save() {
    requireUniqueAmong(dependencies.apis().findByApplicationId(applicationId));
    return dependencies.apis().save(this).attach(dependencies);
  }

  /** 解除引用后删除。 */
  public void delete() {
    requireDeletable();
    dependencies.apis().delete(this);
  }
}
