package com.rbac2.webflux;

import static com.rbac2.webflux.service.port.common.ResourceStatus.ACTIVE;
import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import com.nimbusds.jose.JOSEException;
import com.nimbusds.jose.JWSAlgorithm;
import com.nimbusds.jose.JWSHeader;
import com.nimbusds.jose.crypto.MACSigner;
import com.nimbusds.jwt.JWTClaimsSet;
import com.nimbusds.jwt.SignedJWT;
import com.rbac2.webflux.infrastructure.persistence.entity.UserEntity;
import com.rbac2.webflux.infrastructure.security.ProtectedData;
import com.rbac2.webflux.service.fullpower.domain.gateway.PermissionCatalogGateway;
import com.rbac2.webflux.service.fullpower.domain.repository.UserRepository;
import com.rbac2.webflux.service.port.auth.TokenService;
import com.rbac2.webflux.service.port.common.ResourceStatus;
import java.time.Instant;
import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.util.Base64;
import java.util.Date;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicReference;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.reactive.AutoConfigureWebTestClient;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.cache.CacheManager;
import org.springframework.cache.concurrent.ConcurrentMapCache;
import org.springframework.data.redis.core.ReactiveStringRedisTemplate;
import org.springframework.data.redis.core.ReactiveValueOperations;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.r2dbc.core.DatabaseClient;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.json.JsonCompareMode;
import org.springframework.test.web.reactive.server.WebTestClient;
import reactor.core.publisher.Mono;
import reactor.test.StepVerifier;

/** 使用 H2 R2DBC 真正执行查询。以进程内异步缓存和可切换版本模拟 Redis。 */
@SpringBootTest(properties = {
    "spring.r2dbc.url=r2dbc:h2:mem:///auth;DB_CLOSE_DELAY=-1",
    "spring.r2dbc.username=sa", "spring.r2dbc.password=", "spring.sql.init.mode=always",
    "rbac.aes-key=AAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAA=",
    "rbac.mac-key=BBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBA=",
    "rbac.jwt-key=" + AuthorizationIntegrationTest.KEY
})
@AutoConfigureWebTestClient
class AuthorizationIntegrationTest {
  static final String KEY = "CCCCCCCCCCCCCCCCCCCCCCCCCCCCCCCCCCCCCCCCCCA=";
  private static final String ME = "/auth/me";
  private static final String API = "/auth/api-permissions";
  private static final String PERMISSION = "/auth/permissions/";
  @Autowired
  private WebTestClient http;
  @Autowired
  private DatabaseClient db;
  @Autowired
  private ProtectedData protection;
  @Autowired
  private TokenService tokens;
  @Autowired
  private UserRepository users;
  @Autowired
  private PermissionCatalogGateway catalog;
  @MockitoBean
  private CacheManager caches;
  @MockitoBean
  private ReactiveStringRedisTemplate versions;
  private final ConcurrentMapCache cache = new ConcurrentMapCache("rbac:auth");
  private final AtomicReference<String> global = new AtomicReference<>();
  private final AtomicReference<String> personal = new AtomicReference<>();
  private String token;

  @BeforeEach
  @SuppressWarnings("unchecked")
  void fixture() throws JOSEException {
    ReactiveValueOperations<String, String> values = mock(ReactiveValueOperations.class);
    when(versions.opsForValue()).thenReturn(values);
    when(values.get(anyString())).thenAnswer(call ->
        Mono.justOrEmpty(call.getArgument(0).equals("rbac:auth:version:all") ? global.get() : personal.get()));
    when(caches.getCache("rbac:auth")).thenReturn(cache);
    execute(db.sql("UPDATE sys_application SET status='ACTIVE'"));
    execute(db.sql("UPDATE sys_permission SET status='ACTIVE'"));
    role(1, List.of(22L, 11L));
    role(2, List.of());
    role(3, List.of(12L));
    role(4, List.of(10L));
    user(1, ACTIVE, List.of(3L, 1L));
    user(2, ACTIVE, List.of());
    token = session(1, 1, "course", 600);
  }

  @Test
  @DisplayName("四个接口经过真实过滤器与仓储，返回 MVC 的身份字段、顺序和接口判断")
  void endpoints() throws JOSEException {
    get(ME, token).expectStatus().isOk().expectHeader().valueEquals("Cache-Control", "no-store")
        .expectBody().json("""
            {"subject":"1","no":"example1","name":"测试用户","roles":["R1","R2","R3","R4"],
             "permissions":["menu","course:edit","own"]}
            """, JsonCompareMode.STRICT);
    allowed(PERMISSION + "course:edit", true);
    allowed(PERMISSION + "secret", false);
    allowed(PERMISSION + "missing", false);
    allowed(API + "/missing", false);
    allowed(API + "/empty", false);
    allowed(API + "/ADMIN", false);
    get(API + "/CV", token).expectStatus().isOk().expectBody()
        .jsonPath("$.operationId").isEqualTo("CV").jsonPath("$.allowed").isEqualTo(true);
    get(API, token).expectStatus().isOk().expectBody()
        .jsonPath("$.operationIds").isEqualTo(List.of("CV", "READ"));
    get(API, session(1, 2, "center", 600)).expectStatus().isOk().expectBody()
        .jsonPath("$.operationIds").isEqualTo(List.of("ADMIN", "CV"));
    get(API, session(2, 1, "course", 600)).expectStatus().isOk().expectBody()
        .jsonPath("$.operationIds").isEmpty();
  }

  @Test
  @DisplayName("R2DBC 适配器还原姓名与电话，权限目录保留应用边界")
  void adaptersAndGateway() {
    StepVerifier.create(users.findById(1L)).assertNext(user -> {
      assertThat(user.getName()).isEqualTo("测试用户");
      assertThat(user.getPhone()).isEqualTo("10000000000");
    }).verifyComplete();
    StepVerifier.create(catalog.load("course"))
        .assertNext(items -> assertThat(items.filterActivePermissions(Set.of(10L, 11L, 22L)))
            .containsExactlyInAnyOrder(10L, 11L)).verifyComplete();
  }

  @Test
  @DisplayName("加密缓存可命中，切换用户和全局版本都会重新读取授权")
  void authorizationCache() {
    get(ME, token).expectStatus().isOk();
    String key = "1:course:null:null:getIdentityCurrentUser:[]";
    String encrypted = cache.get(key, String.class);
    assertThat(encrypted).isNotNull().doesNotContain("example1", "测试用户");
    assertThat(protection.decrypt(Base64.getDecoder().decode(encrypted))).contains("example1");
    allowed(API + "/CV", true);
    execute(db.sql("UPDATE sys_permission SET status='DISABLED' WHERE id=10"));
    allowed(API + "/CV", true);
    personal.set("user-version");
    allowed(API + "/CV", false);
    execute(db.sql("UPDATE sys_permission SET status='ACTIVE' WHERE id=10"));
    global.set("all-version");
    allowed(API + "/CV", true);
    assertThat(cache.getNativeCache()).containsKey("1:course:all-version:user-version:getApiAuthority:[\"CV\"]");
  }

  @Test
  @DisplayName("缓存命中前复核会话，停用用户、停用应用或注销均不能继续访问")
  void reauthenticate() {
    allowed(API + "/CV", true);
    user(1, ResourceStatus.DISABLED, List.of(1L, 3L));
    unauthorized(token);
    user(1, ACTIVE, List.of(3L, 1L));
    execute(db.sql("UPDATE sys_application SET status='DISABLED' WHERE id=1"));
    unauthorized(token);
    execute(db.sql("UPDATE sys_application SET status='ACTIVE' WHERE id=1"));
    execute(db.sql("DELETE FROM sys_session WHERE token_hash=:hash").bind("hash", tokens.verify(token).hash()));
    unauthorized(token);
  }

  @Test
  @DisplayName("过期会话、归属不一致、已签名但未登记的令牌均返回 401")
  void invalidSessions() throws JOSEException {
    unauthorized(session(1, 1, "course", -60));
    unauthorized(session(1, 1, "center", 600));
    execute(db.sql("UPDATE sys_session SET user_id=2 WHERE token_hash=:hash").bind("hash", tokens.verify(token).hash()));
    unauthorized(token);
    unauthorized(signed(1, "course", 600, KEY));
    unauthorized(signed(1, "course", -60, KEY));
    unauthorized(signed(1, "course", 600, "AAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAA="));
  }

  @ParameterizedTest
  @ValueSource(strings = {"UPDATE sys_user SET username='changed' WHERE id=1",
      "UPDATE sys_user SET role_set_mac=profile_mac WHERE id=1",
      "UPDATE sys_role SET permission_set_mac=CAST(1 AS BINARY(32)) WHERE id=1"})
  @DisplayName("任一 HMAC 校验失败中止查询，统一错误不泄露数据也不写缓存")
  void integrity(String sql) {
    execute(db.sql(sql));
    get(ME, token).expectStatus().is5xxServerError().expectBody()
        .jsonPath("$.code").isEqualTo("INTERNAL_ERROR").jsonPath("$.detail").isEqualTo("服务内部错误");
    assertThat(cache.getNativeCache()).isEmpty();
  }

  @Test
  @DisplayName("鉴权先于参数校验，合法长度边界可查，超长和非法字符不回显")
  void validation() {
    for (String path : List.of(PERMISSION + "x".repeat(97), API + "/" + "x".repeat(129), API + "/bad!")) {
      get(path, token).expectStatus().isBadRequest().expectBody().jsonPath("$.code").isEqualTo("INVALID_INPUT");
      get(path, "invalid").expectStatus().isUnauthorized();
    }
    allowed(PERMISSION + "x".repeat(96), false);
    allowed(API + "/" + "x".repeat(128), false);
  }

  private void unauthorized(String bearer) {
    get(ME, bearer).expectStatus().isUnauthorized().expectHeader().contentType(MediaType.APPLICATION_PROBLEM_JSON)
        .expectBody().jsonPath("$.code").isEqualTo("UNAUTHENTICATED");
  }

  private void allowed(String path, boolean expected) {
    get(path, token).expectStatus().isOk().expectBody().jsonPath("$.allowed").isEqualTo(expected);
  }

  private WebTestClient.ResponseSpec get(String path, String bearer) {
    return http.get().uri(path).header(HttpHeaders.AUTHORIZATION, "bEaReR  " + bearer + " ").exchange();
  }

  private void execute(DatabaseClient.GenericExecuteSpec query) {
    StepVerifier.create(query.then()).verifyComplete();
  }

  /** 用 H2 的合并语句恢复每个用例的测试账号。 */
  private void user(long id, ResourceStatus status, List<Long> roles) {
    UserEntity row = new UserEntity(id, 1L, "example" + id, "a".repeat(60),
        protection.encrypt("测试用户"), protection.encrypt("10000000000"), status, null, null);
    execute(db.sql("MERGE INTO sys_user KEY(id) VALUES (:id,1,:username,:hash,:name,:phone,:status,:mac,:roles)")
        .bind("id", id).bind("username", row.username()).bind("hash", row.passwordHash())
        .bind("name", row.nameCiphertext()).bind("phone", row.phoneCiphertext()).bind("status", status.name())
        .bind("mac", protection.profile(row)).bind("roles", protection.roles(id, roles)));
  }

  private void role(long id, List<Long> permissions) {
    execute(db.sql("MERGE INTO sys_role KEY(id) VALUES (:id,:name,'ACTIVE',:mac)")
        .bind("id", id).bind("name", "R" + id).bind("mac", protection.permissions(id, permissions)));
  }

  /** 令牌和数据库到期时间独立设置。 */
  private String session(long user, long app, String code, int seconds) throws JOSEException {
    String raw = signed(user, code, 600, KEY);
    execute(db.sql("INSERT INTO sys_session VALUES (:hash,:user,:app,:expiry)")
        .bind("hash", tokens.verify(raw).hash()).bind("user", user).bind("app", app)
        .bind("expiry", LocalDateTime.now(ZoneOffset.UTC).plusSeconds(seconds)));
    return raw;
  }

  private String signed(long user, String code, int seconds, String key) throws JOSEException {
    JWTClaimsSet claims = new JWTClaimsSet.Builder().subject(Long.toString(user)).audience(code)
        .jwtID(UUID.randomUUID().toString()).expirationTime(Date.from(Instant.now().plusSeconds(seconds))).build();
    SignedJWT jwt = new SignedJWT(new JWSHeader(JWSAlgorithm.HS256), claims);
    jwt.sign(new MACSigner(Base64.getDecoder().decode(key)));
    return jwt.serialize();
  }
}
