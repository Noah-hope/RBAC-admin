package com.rbac2.unified.infrastructure.reactive;

import com.rbac2.unified.api.auth.ReactiveAuthorizationHttp;
import com.rbac2.unified.infrastructure.security.DataProtection;
import com.rbac2.unified.service.port.audit.OperationLogUseCase;
import com.rbac2.unified.service.port.auth.ReactivePermissionCheckUseCase;
import com.rbac2.unified.service.port.auth.gateway.TokenVerifier;
import io.r2dbc.spi.ConnectionFactories;
import io.r2dbc.spi.ConnectionFactory;
import io.r2dbc.spi.ConnectionFactoryOptions;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.boot.web.servlet.ServletRegistrationBean;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Profile;
import org.springframework.data.r2dbc.core.R2dbcEntityTemplate;
import org.springframework.http.server.reactive.HttpHandler;
import org.springframework.http.server.reactive.ServletHttpHandlerAdapter;
import org.springframework.r2dbc.connection.R2dbcTransactionManager;
import org.springframework.transaction.TransactionDefinition;
import org.springframework.transaction.reactive.TransactionalOperator;
import org.springframework.transaction.support.DefaultTransactionDefinition;
import org.springframework.web.reactive.function.server.RouterFunction;
import org.springframework.web.reactive.function.server.RouterFunctions;
import org.springframework.web.reactive.function.server.ServerResponse;

/** 在同一个端口挂载 WebFlux 高频读取，管理接口继续由 MVC 管理。 */
@Configuration(proxyBeanMethods = false)
@Profile({"ddd", "fullpower"})
@ConditionalOnProperty(name = "rbac.authorization.reactive.enabled", havingValue = "true")
class ReactiveAuthorizationConfig {
  /** 创建 Spring Data R2DBC 读取端口，共用已有的数据源连接参数。 */
  @Bean
  ReactiveAuthorizationRows authorizationRows(DataProtection protection,
      @Value("${RBAC2_R2DBC_URL:}") String reactiveUrl,
      @Value("${spring.datasource.url}") String jdbcUrl,
      @Value("${spring.datasource.username}") String username,
      @Value("${spring.datasource.password:}") String password) {
    ConnectionFactoryOptions options = ConnectionFactoryOptions.parse(
        reactiveUrl.isBlank() ? fromJdbc(jdbcUrl) : reactiveUrl);
    ConnectionFactory factory = ConnectionFactories.get(options.mutate()
        .option(ConnectionFactoryOptions.USER, username).option(ConnectionFactoryOptions.PASSWORD, password).build());
    R2dbcEntityTemplate repository = new R2dbcEntityTemplate(factory);
    DefaultTransactionDefinition definition = new DefaultTransactionDefinition();
    definition.setReadOnly(true);
    definition.setIsolationLevel(TransactionDefinition.ISOLATION_REPEATABLE_READ);
    TransactionalOperator transaction = TransactionalOperator.create(new R2dbcTransactionManager(factory), definition);
    return new ReactiveAuthorizationRows(repository.getDatabaseClient(), transaction, protection);
  }

  @Bean
  RouterFunction<ServerResponse> reactiveAuthorizationRoutes(
      ReactivePermissionCheckUseCase useCase, TokenVerifier tokens, OperationLogUseCase logs) {
    return new ReactiveAuthorizationHttp(useCase, tokens, logs).routes();
  }

  @Bean
  ServletRegistrationBean<ServletHttpHandlerAdapter> currentUserReadServlet(
      @Qualifier("reactiveAuthorizationRoutes") RouterFunction<ServerResponse> routes) {
    return mount(routes, "rbacCurrentUserRead", "/auth/me");
  }

  @Bean
  ServletRegistrationBean<ServletHttpHandlerAdapter> permissionReadServlet(
      @Qualifier("reactiveAuthorizationRoutes") RouterFunction<ServerResponse> routes) {
    return mount(routes, "rbacPermissionRead", "/auth/permissions");
  }

  @Bean
  ServletRegistrationBean<ServletHttpHandlerAdapter> apiPermissionReadServlet(
      @Qualifier("reactiveAuthorizationRoutes") RouterFunction<ServerResponse> routes) {
    return mount(routes, "rbacApiRead", "/auth/api-permissions");
  }

  private ServletRegistrationBean<ServletHttpHandlerAdapter> mount(
      RouterFunction<ServerResponse> routes, String name, String path) {
    HttpHandler handler = RouterFunctions.toHttpHandler(routes);
    ServletHttpHandlerAdapter servlet = new ServletHttpHandlerAdapter((request, response) -> {
      String context = request.getPath().contextPath().value();
      String base = context.endsWith(path) ? context.substring(0, context.length() - path.length()) : context;
      return handler.handle(request.mutate().contextPath(base).build(), response);
    });
    ServletRegistrationBean<ServletHttpHandlerAdapter> registration =
        new ServletRegistrationBean<>(servlet, path + "/*");
    registration.setName(name);
    registration.setAsyncSupported(true);
    return registration;
  }

  private String fromJdbc(String url) {
    if (url.startsWith("jdbc:h2:mem:")) {
      String database = url.substring("jdbc:h2:mem:".length()).split(";", 2)[0];
      return "r2dbc:h2:mem:///" + database + "?options=MODE=MySQL;DB_CLOSE_DELAY=-1";
    }
    return "r2dbc:" + url.substring("jdbc:".length());
  }
}
