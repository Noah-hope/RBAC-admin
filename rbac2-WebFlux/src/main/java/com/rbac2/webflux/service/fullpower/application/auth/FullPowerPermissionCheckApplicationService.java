package com.rbac2.webflux.service.fullpower.application.auth;

import com.rbac2.webflux.service.port.auth.PermissionCheckUseCase;
import com.rbac2.webflux.service.port.auth.result.IdentityCurrentUserResult;
import java.util.List;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import reactor.core.publisher.Mono;

/** 高频查询入口，每次未命中缓存的查询在一个只读事务中完成。 */
@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class FullPowerPermissionCheckApplicationService implements PermissionCheckUseCase {
  private final PermissionCheckCatalogService catalog;

  /** 当前身份与有效授权。 */
  @Override
  public Mono<IdentityCurrentUserResult> getIdentityCurrentUser() {
    return catalog.currentAuthorization().map(catalog::toResult);
  }

  /** 检查菜单或按钮。 */
  @Override
  public Mono<Boolean> checkIdentityPermission(String permission) {
    return catalog.currentAuthorization().map(auth -> auth.grants().hasPermission(permission));
  }

  /** 一次返回有序列表，无授权时返回空列表。 */
  @Override
  public Mono<List<String>> listApiAuthorities() {
    return catalog.allowedOperations().collectSortedList();
  }

  /** 只要存在同名且可访问的接口即通过。 */
  @Override
  public Mono<Boolean> getApiAuthority(String operationId) {
    return catalog.allowedOperations().any(operationId::equals);
  }
}
