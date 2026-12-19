package com.rbac2.webflux.api.auth;

import java.util.List;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.server.PathContainer;
import org.springframework.web.reactive.function.server.RouterFunction;
import org.springframework.web.reactive.function.server.RouterFunctions;
import org.springframework.web.reactive.function.server.ServerResponse;
import org.springframework.web.util.pattern.PathPattern;
import org.springframework.web.util.pattern.PathPatternParser;

/** 四条高频路由和认证过滤器共用路径定义。 */
@Configuration(proxyBeanMethods = false)
public class AuthRoutes {
  private static final String ME = "/auth/me";
  private static final String PERMISSION = "/auth/permissions/{permission}";
  private static final String APIS = "/auth/api-permissions";
  private static final String API = APIS + "/{operationId}";
  private static final List<PathPattern> PATHS = List.of(ME, PERMISSION, APIS, API).stream()
      .map(PathPatternParser.defaultInstance::parse)
      .toList();

  /** 仅声明高频查询，登录与管理端请求留给 MVC。 */
  @Bean
  RouterFunction<ServerResponse> authRouter(PermissionCheckHandler handler) {
    return RouterFunctions.route()
        .GET(ME, handler::getIdentityCurrentUser)
        .GET(PERMISSION, handler::checkIdentityPermission)
        .GET(APIS, handler::listApiAuthorities)
        .GET(API, handler::getApiAuthority)
        .build();
  }

  /** 未注册的路径仍交给框架返回 404。 */
  static boolean matches(PathContainer path) {
    return PATHS.stream().anyMatch(pattern -> pattern.matches(path));
  }
}
