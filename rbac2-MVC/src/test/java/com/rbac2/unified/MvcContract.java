package com.rbac2.unified;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.request;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.rbac2.unified.infrastructure.config.InitialAdministrator;
import com.rbac2.unified.infrastructure.logging.MongoOperationLogStore;
import com.rbac2.unified.infrastructure.persistence.repository.UserJpaRepository;
import com.rbac2.unified.infrastructure.security.ProtectedData;
import java.nio.charset.StandardCharsets;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import org.junit.jupiter.api.BeforeEach;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.boot.ApplicationRunner;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.autoconfigure.web.servlet.MockMvcPrint;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.cache.CacheManager;
import org.springframework.cache.concurrent.ConcurrentMapCache;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.core.annotation.Order;
import org.springframework.core.io.ClassPathResource;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.ValueOperations;
import org.springframework.http.HttpMethod;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

@SpringBootTest(properties = "spring.datasource.url=jdbc:h2:mem:${app.backend-strategy};MODE=MySQL;DATABASE_TO_LOWER=TRUE")
@Import(MvcContract.Fixtures.class)
@ActiveProfiles("contract")
@AutoConfigureMockMvc(print = MockMvcPrint.NONE)
abstract class MvcContract implements ContractFixture {
  @Override
  public MvcContract client() {
    return this;
  }

  @TestConfiguration
  static class Fixtures {
    @Bean
    @Order(0)
    ApplicationRunner seedPermissionCenter(JdbcTemplate jdbc) {
      return args -> {
        // H2 不支持 MySQL 的 START TRANSACTION，直接复用正式种子数据的 INSERT。
        String seed = new ClassPathResource("db/migration/V1__rbac2_schema.sql")
            .getContentAsString(StandardCharsets.UTF_8);
        for (String statement : seed.substring(seed.indexOf("INSERT INTO"), seed.lastIndexOf("COMMIT")).split(";")) {
          if (!statement.isBlank()) {
            jdbc.execute(statement);
          }
        }
      };
    }
  }
  static final String API = "/api/v1/";
  static final String DEPS = API + "departments";
  static final String USERS = API + "users";
  static final String ROLES = API + "roles";
  static final String APPS = API + "applications";
  static final String RULES = API + "constraints";
  static final String PASSWORD = "test-only-login";
  static final String CENTER = "permission-center";
  static final long VIEW_OWN = 33L;

  @Autowired
  InitialAdministrator admin;
  @Autowired
  @Qualifier("seedPermissionCenter")
  ApplicationRunner seedPermissionCenter;
  @Autowired
  MockMvc http;
  @Autowired
  ObjectMapper json;
  @Autowired
  JdbcTemplate db;
  @Autowired
  ProtectedData protection;
  @Autowired
  UserJpaRepository users;
  @MockitoBean
  MongoOperationLogStore logs;
  @MockitoBean
  StringRedisTemplate redis;
  @MockitoBean(name = "cacheManager")
  CacheManager caches;

  final ConcurrentMapCache cache = new ConcurrentMapCache("rbac:auth");
  String token;

  // 让请求跨越真实事务提交边界，验证写入后的缓存版本切换。
  @BeforeEach
  @SuppressWarnings("unchecked")
  void authenticate() throws Exception {
    // 每个场景以空的 H2 内存库和同一套初始授权开始，不依赖执行顺序。
    try (var connection = db.getDataSource().getConnection()) {
      assertThat(connection.getMetaData().getURL()).startsWith("jdbc:h2:mem:");
    }
    for (String table : db.queryForList(
        "select table_name from information_schema.tables where table_schema='public' and table_type='BASE TABLE'",
        String.class)) {
      db.execute("truncate table " + table + " restart identity");
    }
    seedPermissionCenter.run(null);
    admin.run(null);
    Map<String, String> versions = new ConcurrentHashMap<>();
    ValueOperations<String, String> values = mock(ValueOperations.class);
    when(redis.opsForValue()).thenReturn(values);
    when(values.get(anyString())).thenAnswer(call -> versions.get(call.getArgument(0, String.class)));
    org.mockito.Mockito.doAnswer(call -> versions.put(call.getArgument(0), call.getArgument(1)))
        .when(values).set(anyString(), anyString());
    when(caches.getCache("rbac:auth")).thenReturn(cache);
    when(caches.getCache("rbac:session")).thenReturn(new ConcurrentMapCache("rbac:session"));
    token = login("admin", CENTER);
  }

  static Map<String, Object> role(String name, List<Long> parents, List<Long> permissions) {
    return Map.of("name", name, "description", "", "parentRoleIds", parents, "permissionIds", permissions);
  }

  static Map<String, Object> user(String name, long department) {
    Map<String, Object> data = new HashMap<>();
    data.put("username", name);
    data.put("name", "测试用户");
    data.put("phone", "13500000000");
    data.put("departmentId", department);
    return data;
  }

  static Map<String, Object> registration(String name, long department) {
    var data = user(name, department);
    data.put("initialPassword", PASSWORD);
    return data;
  }

  static Map<String, Object> permission(String code, String type, Long parent, Long... apis) {
    Map<String, Object> data = new HashMap<>();
    data.put("code", code);
    data.put("name", "访问权限");
    data.put("type", type);
    data.put("parentId", parent);
    data.put("apiIds", List.of(apis));
    return data;
  }

  long application(String code) throws Exception {
    return create(APPS, Map.of("code", code, "name", "教学系统"));
  }

  long department(String name, long parent) throws Exception {
    return create(DEPS, Map.of("name", name, "parentId", parent));
  }

  long newRole(String name, Long... permissions) throws Exception {
    return create(ROLES, role(name, List.of(), List.of(permissions)));
  }

  void assign(long user, Long... roles) throws Exception {
    put(USERS + "/" + user + "/roles", Map.of("roleIds", List.of(roles)));
  }

  JsonNode reject(String method, String path, Object data, int expected) throws Exception {
    return call(token, method, path, data, expected);
  }

  String login(String name, String app) throws Exception {
    return call(null, "POST", "/auth/login", Map.of("username", name, "password", PASSWORD,
        "systems", java.util.List.of(app)), 200).required("accessToken").asText();
  }

  JsonNode call(String bearer, String method, String uri, Object body, int status) throws Exception {
    var builder = request(HttpMethod.valueOf(method), uri);
    if (bearer != null) {
      builder.header("Authorization", "Bearer " + bearer);
    }
    if (body != null) {
      builder.contentType("application/json").content(json.writeValueAsBytes(body));
    }
    var response = http.perform(builder).andReturn().getResponse();
    String text = response.getContentAsString(StandardCharsets.UTF_8);
    assertThat(response.getStatus()).as("%s %s %s", method, uri,
        response.getStatus() >= 400 ? text : "").isEqualTo(status);
    if (status == 204) {
      assertThat(text).isEmpty();
      return json.nullNode();
    }
    JsonNode result = json.readTree(text);
    if (status >= 400) {
      assertThat(result.required("status").asInt()).isEqualTo(status);
      String code = result.required("code").asText();
      switch (status) {
        case 400 -> assertThat(code).isEqualTo("INVALID_INPUT");
        case 401 -> assertThat(code).isEqualTo("UNAUTHENTICATED");
        case 403 -> assertThat(code).isEqualTo("FORBIDDEN");
        case 404 -> assertThat(code).isEqualTo("NOT_FOUND");
        case 409 -> assertThat(code).isIn("CONFLICT", "CONSTRAINT_VIOLATION");
        default -> assertThat(code).isNotBlank();
      }
    }
    return result;
  }

  JsonNode get(String uri) throws Exception {
    return call(token, "GET", uri, null, 200);
  }

  long create(String uri, Object body) throws Exception {
    return call(token, "POST", uri, body, 201).required("id").longValue();
  }

  JsonNode put(String uri, Object body) throws Exception {
    return call(token, "PUT", uri, body, 200);
  }

  void delete(String uri) throws Exception {
    call(token, "DELETE", uri, null, 204);
    call(token, "GET", uri, null, 404);
  }

  void status(String uri, String value) throws Exception {
    assertThat(call(token, "PATCH", uri + "/status", Map.of("status", value), 200)
        .required("status").asText()).isEqualTo(value);
  }
}
