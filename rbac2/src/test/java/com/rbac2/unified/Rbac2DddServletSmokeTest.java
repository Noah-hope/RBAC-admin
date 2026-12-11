package com.rbac2.unified;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import jakarta.servlet.ServletContext;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfSystemProperty;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import static org.assertj.core.api.Assertions.assertThat;

/** 用真实 Servlet 容器验证 WebFlux 读路由与 MVC 会话共用一个端口。 */
@ActiveProfiles("ddd")
@EnabledIfSystemProperty(named = "rbac.live-http-test", matches = "true")
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT, properties = {
    "spring.datasource.url=jdbc:h2:mem:ddd-live;MODE=MySQL;DB_CLOSE_DELAY=-1",
    "spring.datasource.username=sa", "spring.datasource.password=",
    "spring.jpa.hibernate.ddl-auto=create-drop", "spring.flyway.enabled=false",
    "spring.jpa.defer-datasource-initialization=true", "spring.sql.init.mode=always",
    "spring.sql.init.data-locations=classpath:test-bootstrap.sql",
    "rbac.bootstrap.username=admin", "rbac.bootstrap.password=demo1234",
    "rbac.authorization.reactive.enabled=true"
})
class Rbac2DddServletSmokeTest {
  @LocalServerPort
  private int port;

  @Autowired
  private ServletContext context;

  @Autowired
  private ObjectMapper json;

  @DynamicPropertySource
  static void keys(DynamicPropertyRegistry registry) throws Exception {
    RbacApiTest.signingKeys(registry);
  }

  /** 通过真实端口完成登录、三个响应式查询、退出和会话失效检查。 */
  @Test
  @DisplayName("T32 同一 Servlet 容器协作运行 MVC 和 WebFlux")
  void servesReactiveReadsOnTheMvcPort() throws Exception {
    assertThat(context.getServletRegistration("rbacCurrentUserRead").getMappings()).containsExactly("/auth/me/*");
    try (HttpClient client = HttpClient.newHttpClient()) {
      HttpResponse<String> signedIn = client.send(request("/auth/login")
          .header("Content-Type", "application/json").POST(HttpRequest.BodyPublishers.ofString(
              "{\"username\":\"admin\",\"password\":\"demo1234\",\"systems\":[\"permission-center\"]}"))
          .build(), HttpResponse.BodyHandlers.ofString());
      assertThat(signedIn.statusCode()).isEqualTo(200);
      String bearer = "Bearer " + json.readTree(signedIn.body()).path("accessToken").asText();
      assertThat(fetch(client, "/auth/me", bearer).path("no").asText()).isEqualTo("admin");
      assertThat(fetch(client, "/auth/permissions/application:view", bearer).path("allowed").asBoolean()).isTrue();
      assertThat(fetch(client, "/auth/api-permissions/listApplications", bearer).path("allowed").asBoolean()).isTrue();
      HttpResponse<String> loggedOut = client.send(request("/auth/logout").header("Authorization", bearer)
          .POST(HttpRequest.BodyPublishers.noBody()).build(), HttpResponse.BodyHandlers.ofString());
      assertThat(loggedOut.statusCode()).isEqualTo(204);
      HttpResponse<String> after = client.send(request("/auth/me").header("Authorization", bearer).GET().build(),
          HttpResponse.BodyHandlers.ofString());
      assertThat(after.statusCode()).isEqualTo(401);
    }
  }

  private JsonNode fetch(HttpClient client, String path, String bearer) throws Exception {
    HttpResponse<String> response = client.send(request(path).header("Authorization", bearer).GET().build(),
        HttpResponse.BodyHandlers.ofString());
    assertThat(response.statusCode()).as(response.body()).isEqualTo(200);
    return json.readTree(response.body());
  }

  private HttpRequest.Builder request(String path) {
    return HttpRequest.newBuilder(URI.create("http://localhost:" + port + path))
        .timeout(java.time.Duration.ofSeconds(8));
  }
}
