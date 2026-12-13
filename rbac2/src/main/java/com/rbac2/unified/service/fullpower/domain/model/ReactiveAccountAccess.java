package com.rbac2.unified.service.fullpower.domain.model;

import com.rbac2.unified.service.fullpower.domain.gateway.ReactiveAccessReader;
import com.rbac2.unified.service.fullpower.domain.gateway.ReactiveAuthorizationCache;
import com.rbac2.unified.service.fullpower.domain.model.AccountAccess.App;
import com.rbac2.unified.service.fullpower.domain.model.RoleHierarchy.Snapshot;
import com.rbac2.unified.service.shared.PermissionCodes;
import java.util.List;
import java.util.Set;
import lombok.RequiredArgsConstructor;
import reactor.core.publisher.Mono;

/** 在同一响应式快照内核对会话、应用准入与权限。 */
@RequiredArgsConstructor
public final class ReactiveAccountAccess {
  private final ReactiveAccessReader directory;
  private final ReactiveAuthorizationCache cache;
  private final String token;
  private final String subject;
  private final TokenAudience audience;
  private final String applicationCode;

  /** 当前会话的角色和有效权限。 */
  public record Current(Account account, List<String> roles, List<String> permissions, String managementRole) {}

  /** 在一致快照中加载当前账号授权。 */
  public Mono<Current> current() {
    return directory.consistent(read().flatMap(data -> {
      ApplicationPrivileges privileges = privileges(data);
      privileges.requireLogin(data.app());
      Mono<List<String>> roles = data.app().mappedRoles()
          ? directory.roleCodes(data.app().id(), privileges.effectiveBusinessRoles())
          : Mono.just(privileges.contributingRoleIds(data.app()));
      return roles.flatMap(items -> cache.read(data, "current", PermissionCodes.class,
          new PermissionCodes(privileges.permissions(data.app()).stream()
              .map(Permission::code).distinct().toList()))
          .map(codes -> new Current(data.account(), items, codes.values(), privileges.managementRole())));
    }));
  }

  /** 在应用准入后判定权限码。 */
  public Mono<Boolean> permission(String permission) {
    return directory.consistent(read().flatMap(data -> {
      ApplicationPrivileges privileges = privileges(data);
      return privileges.loginAllowed(data.app())
          ? cache.read(data, "permission:allowed", Boolean.class,
              privileges.hasPermission(data.app(), permission), permission)
          : Mono.just(false);
    }));
  }

  /** 检查已登记接口的调用权限。 */
  public Mono<Boolean> api(String operation) {
    return directory.consistent(read().flatMap(data -> {
      ApplicationPrivileges privileges = privileges(data);
      return directory.operation(data.app().id(), operation).flatMap(route ->
          privileges.loginAllowed(data.app()) ? cache.read(data, "api:allowed", Boolean.class,
              privileges.allows(data.app(), route), route.id()) : Mono.just(false));
    }));
  }

  private Mono<Access> read() {
    return directory.read(token, subject, audience, applicationCode);
  }

  private ApplicationPrivileges privileges(Access data) {
    return ApplicationPrivileges.from(RoleHierarchy.from(data.graph()), data.account().roles());
  }

  /** 会话对应的账号和直接角色。 */
  public record Account(long id, String username, String name, Long department, Set<Long> roles) {}

  /** 同一授权版本的账号、应用和角色图。 */
  public record Access(App app, Account account, Snapshot graph, long revision) {}
}
