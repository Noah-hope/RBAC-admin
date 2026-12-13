package com.rbac2.unified.service.fullpower.domain.gateway;

import com.rbac2.unified.service.fullpower.domain.model.AccountAccess.App;
import com.rbac2.unified.service.fullpower.domain.model.AccountAccess.Route;
import com.rbac2.unified.service.fullpower.domain.model.AccountAccess.Routes;
import java.util.List;
import java.util.Optional;
import java.util.Set;

/** 权限检查所需的会话主体、应用及 API 登记。 */
public interface AccessDirectory {

  /** 读取账号直接持有的有效角色。 */
  Set<Long> activeRoles(long user);

  /** 按编码查找应用。 */
  Optional<App> application(String code);

  /** 按标识列出所有应用。 */
  List<App> applications();

  /** 按操作标识读取接口及其权限。 */
  Optional<Route> operation(long app, String operation);

  /** 按请求方法和路径定位接口。 */
  Optional<Route> route(long app, String method, String path);

  /** 按页列出应用接口。 */
  Routes routes(long app, int page, int size);

  /** 读取应用定义的角色编码。 */
  List<String> roleCodes(long app, List<Long> roles);
}
