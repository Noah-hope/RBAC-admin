package com.rbac2.webflux.service.fullpower.domain.model;

import com.rbac2.webflux.service.fullpower.domain.collaboration.UserDependencies;
import com.rbac2.webflux.service.port.common.ResourceStatus;
import java.util.List;
import java.util.Set;
import java.util.function.Function;
import java.util.function.Predicate;
import lombok.Getter;
import lombok.RequiredArgsConstructor;
import reactor.core.publisher.Flux;
import reactor.core.publisher.Mono;

/** 已验签的用户。读取当前应用授权时，由用户协调角色、权限目录与接口。 */
@RequiredArgsConstructor
public final class User {
  /** 先绑定本次查询的授权快照，再逐个判断接口是否可访问。 */
  private static final Function<Grants, Predicate<Api>> CAN_ACCESS =
      grants -> api -> api.allows(grants.applicationId(), grants.permissionIds());

  @Getter
  private final Long id;
  @Getter
  private final String username;
  @Getter
  private final String name;
  @Getter
  private final String phone;
  private final ResourceStatus status;
  private final Set<Long> roleIds;
  private UserDependencies dependencies;

  /** 由目录为本次查询装配协作端口。 */
  public User attach(UserDependencies dependencies) {
    this.dependencies = dependencies;
    return this;
  }

  /** 停用账号不再提供授权。 */
  public boolean isActive() {
    return status == ResourceStatus.ACTIVE;
  }

  /** 单次只读事务内顺序读取完整角色集合及目标应用权限。 */
  public Mono<Grants> grants(String applicationCode) {
    return dependencies.roles().findAll()
        .collectList()
        .map(RoleHierarchy::new)
        .flatMap(roles -> dependencies.permissions().load(applicationCode)
            .map(catalog -> calculateGrants(roles, catalog)));
  }

  /** 算出同一快照中的角色名称、权限标识及接口鉴权所需的权限 ID。 */
  private Grants calculateGrants(RoleHierarchy roles, PermissionCatalog catalog) {
    BusinessApplication app = catalog.getApplication();
    Set<Long> directRoleIds = isActive() && app.isActive() ? roleIds : Set.of();
    Set<Long> effectivePermissionIds = roles.effectivePermissions(directRoleIds, catalog);
    List<String> permissionCodes = effectivePermissionIds.stream()
        .sorted()
        .map(catalog::codeOf)
        .toList();
    return new Grants(app.id(), roles.roleNames(directRoleIds), permissionCodes, effectivePermissionIds);
  }

  /** 列表和单项鉴权共用同一个访问判定。 */
  public Flux<String> allowedOperations(Grants grants) {
    return dependencies.apis().findByApplicationId(grants.applicationId())
        .filter(CAN_ACCESS.apply(grants))
        .map(Api::operationId)
        .distinct();
  }

  /** 用户在一个应用中的有效授权快照。 */
  public record Grants(Long applicationId, List<String> roles, List<String> permissions, Set<Long> permissionIds) {
    /** 权限标识区分大小写。 */
    public boolean hasPermission(String code) {
      return permissions.contains(code);
    }
  }
}
