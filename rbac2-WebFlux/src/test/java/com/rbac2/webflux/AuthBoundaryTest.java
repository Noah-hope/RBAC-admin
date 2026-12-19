package com.rbac2.webflux;

import java.util.stream.Stream;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.MethodSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.reactive.AutoConfigureWebTestClient;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.test.web.reactive.server.WebTestClient;

/** 未认证请求应在任何数据库和缓存访问之前被拒绝。 */
@SpringBootTest(properties = {
    "spring.r2dbc.url=r2dbc:h2:mem:///boundary",
    "spring.r2dbc.username=sa", "spring.r2dbc.password=",
    "rbac.aes-key=AAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAA=",
    "rbac.mac-key=BBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBA=",
    "rbac.jwt-key=CCCCCCCCCCCCCCCCCCCCCCCCCCCCCCCCCCCCCCCCCCA="
})
@AutoConfigureWebTestClient
class AuthBoundaryTest {
  @Autowired
  private WebTestClient http;

  static Stream<String> paths() {
    return Stream.of("/auth/me", "/auth/api-permissions", "/auth/api-permissions/CV", "/auth/permissions/x");
  }

  @Test
  @DisplayName("高频工程没有登录和管理路由，不支持的请求方法保留 Allow 响应头")
  void protocol() {
    http.post().uri("/auth/login").exchange().expectStatus().isNotFound()
        .expectBody().jsonPath("$.code").isEqualTo("NOT_FOUND");
    http.get().uri("/api/v1/users").exchange().expectStatus().isNotFound();
    http.post().uri("/auth/me").exchange().expectStatus().isEqualTo(405)
        .expectHeader().valueEquals("Allow", "GET")
        .expectBody().jsonPath("$.code").isEqualTo("INVALID_INPUT");
  }

  @ParameterizedTest
  @ValueSource(strings = {"Basic example", "Bearer    ", "Bearer invalid"})
  @DisplayName("错误认证方式、空令牌和无效令牌返回 401")
  void invalidHeader(String header) {
    http.get().uri("/auth/me").header("Authorization", header).exchange()
        .expectStatus().isUnauthorized().expectBody()
        .jsonPath("$.title").isEqualTo("凭据错误、会话过期或已注销");
  }

  @ParameterizedTest
  @MethodSource("paths")
  @DisplayName("四条高频路由缺少令牌一律返回认证错误")
  void rejectMissingToken(String path) {
    http.get().uri(path).exchange().expectStatus().isUnauthorized()
        .expectHeader().contentType(MediaType.APPLICATION_PROBLEM_JSON)
        .expectBody().jsonPath("$.code").isEqualTo("UNAUTHENTICATED")
        .jsonPath("$.violations").isArray();
  }
}
