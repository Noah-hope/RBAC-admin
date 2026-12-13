package com.rbac2.unified;

import jakarta.servlet.AsyncContext;
import jakarta.servlet.ReadListener;
import jakarta.servlet.ServletContext;
import jakarta.servlet.ServletInputStream;
import jakarta.servlet.ServletOutputStream;
import jakarta.servlet.ServletRegistration;
import jakarta.servlet.WriteListener;
import java.io.IOException;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.boot.web.servlet.ServletRegistrationBean;
import org.springframework.context.ApplicationContext;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.server.reactive.ServletHttpHandlerAdapter;
import org.springframework.mock.web.MockAsyncContext;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.mock.web.MockServletConfig;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.web.reactive.server.WebTestClient;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.web.reactive.function.server.RouterFunction;
import org.springframework.web.reactive.function.server.ServerResponse;
import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** 使用 DDD 运行与结构化实现相同的 RBAC2 HTTP 验收用例。 */
@ActiveProfiles(profiles = "ddd", inheritProfiles = false)
@TestPropertySource(properties = {
    "spring.datasource.url=jdbc:h2:mem:rbac2-ddd;MODE=MySQL;DB_CLOSE_DELAY=-1",
    "rbac.authorization.reactive.enabled=true"
})
class Rbac2DddTest extends Rbac2StructuredTest {
  @Autowired
  private ApplicationContext context;

  @Autowired
  @Qualifier("reactiveAuthorizationRoutes")
  private RouterFunction<ServerResponse> reactiveRoutes;

  @Autowired
  @Qualifier("currentUserReadServlet")
  private ServletRegistrationBean<ServletHttpHandlerAdapter> identityServlet;

  @Autowired
  private MockMvc mvc;

  @Autowired
  private RedisTestServer redis;

  /** 高频读接口应在实际容器中由异步 HTTP 适配器接收。 */
  @Test
  @DisplayName("T32 DDD 高频读接口注册到独立的异步请求处理器")
  void routesHighFrequencyReadsThroughTheReactiveServlet() {
    assertThat(context.getBeansOfType(ServletRegistrationBean.class).values())
        .filteredOn(registration -> registration.getServlet() instanceof
            org.springframework.http.server.reactive.ServletHttpHandlerAdapter)
        .flatExtracting(ServletRegistrationBean::getUrlMappings)
        .containsExactlyInAnyOrder("/auth/me/*", "/auth/permissions/*", "/auth/api-permissions/*");
  }

  /** Servlet 容器的上下文路径由适配器移除，随后由 WebFlux 匹配公开 API。 */
  @Test
  @DisplayName("T32 Servlet 适配器支持带应用上下文路径的异步读请求")
  void servletDispatchesTheMountedPathToWebFlux() throws Exception {
    String token = login("admin", "permission-center");
    ServletContext servletContext = mock(ServletContext.class);
    ServletRegistration mapping = mock(ServletRegistration.class);
    when(servletContext.getServletRegistration(identityServlet.getServletName())).thenReturn(mapping);
    when(mapping.getMappings()).thenReturn(identityServlet.getUrlMappings());
    ServletHttpHandlerAdapter servlet = identityServlet.getServlet();
    servlet.init(new MockServletConfig(servletContext, identityServlet.getServletName()));

    CountDownLatch finished = new CountDownLatch(1);
    ReadyResponse response = new ReadyResponse();
    MockHttpServletRequest request = new MockHttpServletRequest("GET", "/rbac/auth/me") {
      @Override
      public ServletInputStream getInputStream() {
        return new EmptyRequestBody();
      }

      @Override
      public AsyncContext startAsync() {
        setAsyncStarted(true);
        return new MockAsyncContext(this, response) {
          @Override
          public void complete() {
            super.complete();
            finished.countDown();
          }
        };
      }
    };
    request.setContextPath("/rbac");
    request.setServletPath("/auth/me");
    request.setAsyncSupported(true);
    request.addHeader(HttpHeaders.AUTHORIZATION, "Bearer " + token);

    servlet.service(request, response);

    assertThat(finished.await(5, TimeUnit.SECONDS)).isTrue();
    assertThat(response.getStatus()).isEqualTo(200);
    assertThat(response.getHeader(HttpHeaders.CACHE_CONTROL)).isEqualTo("no-store");
    assertThat(response.getContentAsString()).contains("\"no\":\"admin\"");
  }

  /** GET 请求没有正文，向 Servlet 适配器提供可注册监听器的输入流。 */
  private static final class EmptyRequestBody extends ServletInputStream {
    @Override
    public boolean isFinished() {
      return true;
    }

    @Override
    public boolean isReady() {
      return true;
    }

    @Override
    public void setReadListener(ReadListener listener) {
      // 此 GET 测试不会订阅请求正文。
    }

    @Override
    public int read() {
      return -1;
    }
  }

  /** 测试响应始终可写，Servlet 仍使用真实的异步响应适配。 */
  private static final class ReadyResponse extends MockHttpServletResponse {
    private final ServletOutputStream delegate = super.getOutputStream();
    private final ServletOutputStream output = new ServletOutputStream() {
      @Override
      public boolean isReady() {
        return true;
      }

      @Override
      public void setWriteListener(WriteListener listener) {
        // 内存缓冲始终可写。
      }

      @Override
      public void write(int value) throws IOException {
        delegate.write(value);
      }
    };

    @Override
    public ServletOutputStream getOutputStream() {
      return output;
    }
  }

  /** 应用停用后，WebFlux 各路由沿用相同的会话和单项检查契约。 */
  @Test
  @DisplayName("T05、T32 WebFlux 在应用停用后返回拒绝结果")
  void reactiveChecksReturnDeniedForDisabledApplication() throws Exception {
    String token = disabledApplicationSession("disabled-check-r2dbc");
    WebTestClient client = reactiveClient(token);
    client.get().uri("/auth/me").exchange().expectStatus().isForbidden()
        .expectBody().jsonPath("$.code").isEqualTo("APPLICATION_DISABLED");
    client.get().uri("/auth/permissions/application:login").exchange().expectStatus().isOk()
        .expectBody().jsonPath("$.allowed").isEqualTo(false);
    client.get().uri("/auth/api-permissions/checkable").exchange().expectStatus().isOk()
        .expectBody().jsonPath("$.allowed").isEqualTo(false);
    client.get().uri("/auth/api-permissions/unregistered").exchange().expectStatus().isNotFound();
  }

  /** WebFlux 通过 R2DBC 读取真实 H2 会话和授权，并立即感知 MVC 退出。 */
  @Test
  @DisplayName("T32 WebFlux 三条读取路由使用 R2DBC 并观察缓存与退出")
  void reactiveReadsObserveCachedResultsAndRevokedSessions() throws Exception {
    String token = login("admin", "permission-center");
    WebTestClient client = reactiveClient(token);

    client.get().uri("/auth/me").exchange().expectStatus().isOk()
        .expectHeader().valueEquals(HttpHeaders.CACHE_CONTROL, "no-store")
        .expectBody().jsonPath("$.no").isEqualTo("admin");
    int writes = redis.writes();
    for (int read = 0; read < 2; read++) {
      client.get().uri("/auth/permissions/application:view").exchange().expectStatus().isOk()
          .expectBody().jsonPath("$.allowed").isEqualTo(true);
    }
    assertThat(redis.writes()).isEqualTo(writes + 1);
    client.get().uri("/auth/api-permissions/listApplications").exchange().expectStatus().isOk()
        .expectBody().jsonPath("$.allowed").isEqualTo(true);
    client.get().uri("/auth/api-permissions/unregistered").exchange().expectStatus().isNotFound()
        .expectHeader().contentType(MediaType.APPLICATION_PROBLEM_JSON)
        .expectBody().jsonPath("$.code").isEqualTo("NOT_FOUND");

    mvc.perform(auth(post("/auth/logout"), token)).andExpect(status().isNoContent());
    client.get().uri("/auth/me").exchange().expectStatus().isUnauthorized()
        .expectBody().jsonPath("$.code").isEqualTo("UNAUTHENTICATED");
  }

  /** 对真实的 WebFlux 路由使用测试会话。 */
  private WebTestClient reactiveClient(String token) {
    return WebTestClient.bindToRouterFunction(reactiveRoutes).configureClient()
        .defaultHeader(HttpHeaders.AUTHORIZATION, "Bearer " + token).build();
  }
}
