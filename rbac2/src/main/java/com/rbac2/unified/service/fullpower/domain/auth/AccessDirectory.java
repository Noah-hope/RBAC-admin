package com.rbac2.unified.service.fullpower.domain.auth;

import java.util.List;
import java.util.Optional;
import java.util.Set;

/** 权限检查所需的会话主体、应用及 API 登记。 */
public interface AccessDirectory {
  /** 应用的启用状态和角色码模式。 */
  record App(long id, String name, String code, boolean enabled, boolean mappedRoles) {}

  /** API 登记及能访问该接口的权限。 */
  record Route(long id, String operation, String method, Set<Long> permissions) {}

  /** 一个应用的 API 查询页。 */
  record Routes(List<Route> items, long total) {}

  Set<Long> activeRoles(long user);
  Optional<App> application(String code);
  List<App> applications();
  Optional<Route> operation(long app, String operation);
  Optional<Route> route(long app, String method, String path);
  Routes routes(long app, int page, int size);
  List<String> roleCodes(long app, List<Long> roles);
}
