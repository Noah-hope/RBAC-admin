package com.rbac2.webflux;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import com.nimbusds.jose.JWSAlgorithm;
import com.nimbusds.jose.JWSHeader;
import com.nimbusds.jose.crypto.MACSigner;
import com.nimbusds.jwt.JWTClaimsSet;
import com.nimbusds.jwt.SignedJWT;
import com.rbac2.webflux.infrastructure.persistence.entity.UserEntity;
import com.rbac2.webflux.infrastructure.security.ProtectedData;
import com.rbac2.webflux.service.port.common.ResourceStatus;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.time.Instant;
import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.util.Base64;
import java.util.Date;
import java.util.List;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.test.autoconfigure.web.reactive.AutoConfigureWebTestClient;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.cache.CacheManager;
import org.springframework.cache.concurrent.ConcurrentMapCache;
import org.springframework.data.redis.core.ReactiveStringRedisTemplate;
import org.springframework.data.redis.core.ReactiveValueOperations;
import org.springframework.r2dbc.core.DatabaseClient;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.reactive.server.WebTestClient;
import reactor.core.publisher.Mono;
import reactor.test.StepVerifier;

@SpringBootTest(properties = "spring.r2dbc.url=r2dbc:h2:mem:///contracts?options=MODE=MySQL;DB_CLOSE_DELAY=-1")
@AutoConfigureWebTestClient(timeout = "20000")
@ActiveProfiles("contract")
class HighFrequencyTest {
  @Autowired
  WebTestClient http;
  @Autowired
  DatabaseClient db;
  @Autowired
  ProtectedData data;
  @Value("${rbac.jwt-key}")
  String key;
  @MockitoBean(name = "cacheManager")
  CacheManager manager;
  @MockitoBean
  ReactiveStringRedisTemplate redis;

  private final ConcurrentMapCache cache = new ConcurrentMapCache("rbac:auth");
  private String token;
  private String version = "1";
  private UserEntity user;

  @BeforeEach
  @SuppressWarnings("unchecked")
  void prepareSession() throws Exception {
    ReactiveValueOperations<String, String> values = mock(ReactiveValueOperations.class);
    when(redis.opsForValue()).thenReturn(values);
    when(values.get(anyString())).thenAnswer(call -> Mono.just(version));
    when(manager.getCache("rbac:auth")).thenReturn(cache);

    Instant expiry = Instant.now().plusSeconds(3600);
    var claims = new JWTClaimsSet.Builder().subject("1").audience("permission-center")
        .expirationTime(Date.from(expiry)).build();
    var jwt = new SignedJWT(new JWSHeader(JWSAlgorithm.HS256), claims);
    jwt.sign(new MACSigner(Base64.getDecoder().decode(key)));
    token = jwt.serialize();
    byte[] hash = MessageDigest.getInstance("SHA-256").digest(token.getBytes(StandardCharsets.UTF_8));
    user = new UserEntity(1L, 1L, "admin", "unused", data.encrypt("管理员"), data.encrypt("123"),
        ResourceStatus.ACTIVE, null, data.roles(1L, List.of(1L)));
    write("DELETE FROM sys_session");
    write("DELETE FROM sys_role");
    write("DELETE FROM sys_user");
    write("DELETE FROM sys_user_role");
    write("INSERT INTO sys_user_role VALUES (1,1)");
    write("DELETE FROM sys_role_permission");
    write("INSERT INTO sys_role_permission VALUES (2,1),(2,2),(2,3),(2,4)");
    write("UPDATE sys_application SET status='ACTIVE'");
    write("UPDATE sys_permission SET status='ACTIVE'");
    write("INSERT INTO sys_session VALUES (?,1,1,?)", hash, LocalDateTime.ofInstant(expiry, ZoneOffset.UTC));
    write("INSERT INTO sys_user VALUES (1,1,'admin','unused',?,?,'ACTIVE',?,?)",
        user.nameCiphertext(), user.phoneCiphertext(), data.profile(user), user.roleSetMac());
    write("INSERT INTO sys_role VALUES (1,'管理员','ACTIVE',?),(2,'成员','ACTIVE',?)",
        data.permissions(1L, List.of()), data.permissions(2L, List.of(1L, 2L, 3L, 4L)));
  }

  private void write(String statement, Object... parameters) {
    var sql = db.sql(statement);
    for (int i = 0; i < parameters.length; i++) {
      sql = sql.bind(i, parameters[i]);
    }
    StepVerifier.create(sql.then()).verifyComplete();
  }

  private WebTestClient.ResponseSpec get(String path) {
    return http.get().uri(path).headers(headers -> headers.setBearerAuth(token)).exchange();
  }

  @ParameterizedTest
  @ValueSource(strings = {"/auth/me", "/auth/permissions/users", "/auth/api-permissions",
      "/auth/api-permissions/listUsers"})
  @DisplayName("BE-R15-01 各路由均拒绝无会话和注销后的缓存读取")
  void revokedSession(String path) {
    http.get().uri(path).exchange().expectStatus().isUnauthorized();
    get(path).expectStatus().isOk().expectHeader().valueEquals("Cache-Control", "no-store");
    write("DELETE FROM sys_session");
    get(path).expectStatus().isUnauthorized().expectBody().jsonPath("$.code").isEqualTo("UNAUTHENTICATED");
  }

  @Test
  @DisplayName("BE-R2-01、BE-R15-01 本人身份包含继承权限，排除其他应用和敏感字段")
  void identity() {
    get("/auth/me").expectStatus().isOk().expectBody()
        .jsonPath("$.subject").isEqualTo("1")
        .jsonPath("$.no").isEqualTo("admin")
        .jsonPath("$.name").isEqualTo("管理员")
        .jsonPath("$.roles").value(org.hamcrest.Matchers.containsInAnyOrder("管理员", "成员"))
        .jsonPath("$.phone").doesNotExist()
        .jsonPath("$.password").doesNotExist()
        .jsonPath("$.passwordHash").doesNotExist()
        .jsonPath("$.permissions").value(org.hamcrest.Matchers.containsInAnyOrder(
            "application:login", "users", "users:view"));
  }

  @Test
  @DisplayName("BE-R2-02、BE-R15-01 区分授权、无授权和其他应用的权限")
  void permissionDecision() {
    allowed("/auth/permissions/users:view", true);
    allowed("/auth/permissions/Users:view", false);
    allowed("/auth/permissions/users:edit", false);
    allowed("/auth/permissions/course:read", false);
  }

  private void allowed(String path, boolean value) {
    get(path).expectStatus().isOk().expectBody().jsonPath("$.allowed").isEqualTo(value);
  }

  @Test
  @DisplayName("BE-R2-03、BE-R15-01 命中任一关联权限即可调用，列表排除其他应用")
  void apiDecision() {
    get("/auth/api-permissions").expectStatus().isOk().expectBody()
        .jsonPath("$.operationIds.length()").isEqualTo(1)
        .jsonPath("$.operationIds[0]").isEqualTo("listUsers");
    for (String id : List.of("listUsers", "ListUsers", "editUser", "readCourse", "unbound", "missing")) {
      get("/auth/api-permissions/" + id).expectStatus().isOk().expectBody()
          .jsonPath("$.operationId").isEqualTo(id)
          .jsonPath("$.allowed").isEqualTo(id.equals("listUsers"));
    }
  }

  @ParameterizedTest
  @ValueSource(strings = {"/auth/permissions/", "/auth/api-permissions/"})
  @DisplayName("BE-R2-04 标识上限可查，超长或非法字符返回 400")
  void identifierBounds(String path) {
    String max = path + "a".repeat(path.equals("/auth/permissions/") ? 96 : 128);
    allowed(path + "a", false);
    allowed(path + "a.b:c_d-2", false);
    allowed(max.substring(0, max.length() - 1), false);
    allowed(max, false);
    get(max + "x").expectStatus().isBadRequest().expectBody().jsonPath("$.code").isEqualTo("INVALID_INPUT");
    get(path + "bad!").expectStatus().isBadRequest();
  }

  @Test
  @DisplayName("BE-R12-02 同版本复用读结果，版本变化后停用菜单使按钮失效")
  void reactiveCache() {
    String route = "/auth/permissions/users:view";
    allowed(route, true);
    write("UPDATE sys_permission SET status='DISABLED' WHERE id=2");
    allowed(route, true);
    version = "2";
    allowed(route, false);
    assertThat(cache.getNativeCache()).hasSize(2);
  }

  @ParameterizedTest
  @ValueSource(strings = {"UPDATE sys_application SET status='DISABLED' WHERE id=1",
      "UPDATE sys_session SET expires_at=TIMESTAMP '2000-01-01 00:00:00'",
      "UPDATE sys_session SET application_id=2", "UPDATE sys_session SET user_id=2"})
  @DisplayName("BE-R15-02 过期、主体或应用错配、账号或应用停用立即拒绝")
  void invalidSession(String sql) {
    get("/auth/me").expectStatus().isOk();
    write(sql);
    get("/auth/me").expectStatus().isUnauthorized();
  }

  @Test
  @DisplayName("BE-R15-02 正常停用账号后即使缓存命中也拒绝会话")
  void disabledAccount() {
    get("/auth/me").expectStatus().isOk();
    var disabled = new UserEntity(user.id(), user.departmentId(), user.username(), user.passwordHash(),
        user.nameCiphertext(), user.phoneCiphertext(), ResourceStatus.DISABLED, null, user.roleSetMac());
    write("UPDATE sys_user SET status='DISABLED', profile_mac=?", data.profile(disabled));
    get("/auth/me").expectStatus().isUnauthorized();
  }

  @ParameterizedTest
  @ValueSource(strings = {"UPDATE sys_user SET username='changed'", "DELETE FROM sys_user_role",
      "DELETE FROM sys_role_permission WHERE permission_id=4", "DELETE FROM sys_role_permission"})
  @DisplayName("BE-R11-02 资料或完整关系集合与签名不一致时不返回授权数据")
  void integrity(String sql) {
    write(sql);
    get("/auth/me").expectStatus().isEqualTo(500).expectBody()
        .jsonPath("$.code").isEqualTo("INTERNAL_ERROR")
        .jsonPath("$.detail").isEqualTo("服务内部错误")
        .jsonPath("$.permissions").doesNotExist();
  }

  @ParameterizedTest
  @ValueSource(strings = {"/auth/me", "/auth/permissions/users", "/auth/api-permissions",
      "/auth/api-permissions/listUsers"})
  @DisplayName("BE-R15-03 四项查询仅接受 GET，已登录用户使用 POST 也返回 405")
  void rejectWriteMethod(String path) {
    http.post().uri(path).headers(headers -> headers.setBearerAuth(token)).exchange()
        .expectStatus().isEqualTo(405).expectHeader().valueEquals("Allow", "GET")
        .expectBody().jsonPath("$.status").isEqualTo(405).jsonPath("$.code").isEqualTo("INVALID_INPUT");
  }

  @Test
  @DisplayName("BE-R15-04 无效凭据不能读取已缓存的身份，原有效会话不受影响")
  void rejectInvalidCredentials() {
    get("/auth/me").expectStatus().isOk();
    for (String header : List.of("Bearer ", "Bearer invalid", "Basic invalid")) {
      http.get().uri("/auth/me").header("Authorization", header).exchange()
          .expectStatus().isUnauthorized().expectBody()
          .jsonPath("$.code").isEqualTo("UNAUTHENTICATED")
          .jsonPath("$.subject").doesNotExist().jsonPath("$.permissions").doesNotExist();
    }
    get("/auth/me").expectStatus().isOk().expectBody().jsonPath("$.subject").isEqualTo("1");
  }

  @Test
  @DisplayName("BE-R15-05 停用菜单或按钮后原令牌仍有效，清单和单项判断同步变化")
  void emptyApiListAfterRevocation() {
    checkViewAccess(true);
    write("UPDATE sys_permission SET status='DISABLED' WHERE id=2");
    version = "2";
    checkViewAccess(false);
    write("UPDATE sys_permission SET status='DISABLED' WHERE id=3");
    write("UPDATE sys_permission SET status='ACTIVE' WHERE id=2");
    version = "3";
    checkViewAccess(false);
    write("UPDATE sys_permission SET status='ACTIVE' WHERE id=3");
    version = "4";
    checkViewAccess(true);
  }

  /** 每次使用同一会话核对身份、按钮、接口清单与单项结果。 */
  private void checkViewAccess(boolean expected) {
    get("/auth/me").expectStatus().isOk().expectBody()
        .jsonPath("$.permissions").value(org.hamcrest.Matchers.hasItem("application:login"));
    allowed("/auth/permissions/users:view", expected);
    get("/auth/api-permissions").expectStatus().isOk().expectBody()
        .jsonPath("$.operationIds").isEqualTo(expected ? List.of("listUsers") : List.of());
    allowed("/auth/api-permissions/listUsers", expected);
  }
}
