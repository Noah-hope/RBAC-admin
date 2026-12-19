package com.rbac2.webflux.service.port.auth;

import com.rbac2.webflux.service.port.auth.result.IdentityCurrentUserResult;
import java.util.List;
import reactor.core.publisher.Mono;

/** 接入应用高频查询与鉴权（4 个接口，MVC 与 WebFlux+R2DBC 双工程结果须一致）。 */
public interface PermissionCheckUseCase {

  /** 仅返回当前会话所属应用下的有效菜单和按钮标识，不混入其他应用。 */
  Mono<IdentityCurrentUserResult> getIdentityCurrentUser();

  /** 权限未登记、已停用，或所属菜单已停用时均返回 false。 */
  Mono<Boolean> checkIdentityPermission(String permission);

  /** 返回当前应用内去重后的可调用 operationId，无权时返回空列表。 */
  Mono<List<String>> listApiAuthorities();

  /** 当前应用内该接口关联的权限有任一项有效且用户持有时返回 true。 */
  Mono<Boolean> getApiAuthority(String operationId);
}
