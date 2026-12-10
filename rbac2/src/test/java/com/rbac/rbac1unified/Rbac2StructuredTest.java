package com.rbac.rbac1unified;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.rbac.rbac1unified.service.SessionUser;
import com.rbac.rbac1unified.service.UserAuthorizationService;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;
import org.junit.jupiter.api.DisplayName;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.support.TransactionTemplate;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import org.springframework.web.servlet.mvc.method.annotation.RequestMappingHandlerMapping;

/** RBAC2 结构化功能通过真实接口、事务和数据库验证。 */
@ActiveProfiles("structured")
@SpringBootTest(properties = {
    "spring.datasource.url=jdbc:h2:mem:rbac2-structured;MODE=MySQL;DB_CLOSE_DELAY=-1",
    "spring.datasource.username=sa", "spring.datasource.password=",
    "spring.jpa.hibernate.ddl-auto=create-drop", "spring.flyway.enabled=false",
    "spring.jpa.defer-datasource-initialization=true", "spring.sql.init.mode=always",
    "spring.sql.init.data-locations=classpath:test-bootstrap.sql",
    "rbac.bootstrap.username=admin", "rbac.bootstrap.password=demo1234",
    "rbac.data-protection.key=AAECAwQFBgcICQoLDA0ODxAREhMUFRYXGBkaGxwdHh8="
})
@AutoConfigureMockMvc
@Import(Rbac2StructuredTest.RedisFixture.class)
class Rbac2StructuredTest {

  private static final String LOGIN = "/auth/login";
  private static final String USERS = "/api/v1/users";
  private static final String USER = USERS + "/{id}";
  private static final String USER_ROLES = USER + "/roles";
  private static final String ROLES = "/api/v1/roles";
  private static final String APPS = "/api/v1/applications";
  private static final String APP = APPS + "/{id}";
  private static final String RULES = "/api/v1/constraints";
  private static final String RULE = RULES + "/{id}";
  private static final String DEPARTMENTS = "/api/v1/departments";
  private static final String BATCH = "/api/v1/user-role-assignments";
  private static final String CENTER = "permission-center";
  private static final String PASSWORD = "demo1234";
  @Autowired
  private RedisTestServer redis;

  @Autowired private MockMvc mvc;
  @Autowired private ObjectMapper json;
  @Autowired private JdbcTemplate db;
  @Autowired private RequestMappingHandlerMapping routes;
  @Autowired private UserAuthorizationService authorization;
  @Autowired private TransactionTemplate transactions;

  /** 复用原 HTTP 验收的临时签名密钥。 */
  @DynamicPropertySource
  static void signingKeys(DynamicPropertyRegistry properties) throws Exception {
    RbacApiTest.signingKeys(properties);
    properties.add("rbac.cache.redis.uri", () -> "redis://test-cache");
  }

  /** HTTP 测试通过真实缓存协议处理读写。 */
  @TestConfiguration
  static class RedisFixture {
    @Bean
    RedisTestServer redisFixture() {
      return new RedisTestServer();
    }
  }

  /** 名额满时一次批量分配不得留下部分授权。 */
  @Test
  @DisplayName("T17、T19、T23 规则生命周期与有效角色人数整批校验")
  void cardinalityCountsInheritedHoldersAndRollsBackBatch() throws Exception {
    String admin = login("admin", CENTER);
    long department = department(admin, "人数验证部门");
    long first = user(admin, department, "rbac2-holder-a");
    long second = user(admin, department, "rbac2-holder-b");
    long parent = role(admin, "人数受限角色", List.of(), List.of());
    long child = role(admin, "继承受限角色", List.of(), List.of(parent));
    long rule = create(admin, RULES, Map.of("name", "至多一名用户", "type", "CARDINALITY",
        "relation", "USER_ROLE", "status", "ACTIVE", "memberIds", List.of(parent), "limit", 1));
    mvc.perform(body(patch(BATCH), admin,
            Map.of("action", "GRANT", "userIds", List.of(first, second), "roleIds", List.of(child))))
        .andExpect(status().isConflict())
        .andExpect(jsonPath("$.code").value("CONSTRAINT_VIOLATION"))
        .andExpect(jsonPath("$.violations[0].actual").value(2));
    mvc.perform(auth(get(RULE, rule), admin)).andExpect(status().isOk())
        .andExpect(jsonPath("$.usage.used").value(0));
    mvc.perform(body(put(USER_ROLES, first), admin, Map.of("roleIds", List.of(parent, child))))
        .andExpect(status().isOk());
    mvc.perform(auth(get(RULE, rule), admin)).andExpect(status().isOk())
        .andExpect(jsonPath("$.usage.used").value(1));
    mvc.perform(body(patch(RULE, rule), admin, Map.of("status", "DISABLED")))
        .andExpect(status().isOk());
    mvc.perform(body(put(USER_ROLES, second), admin, Map.of("roleIds", List.of(child))))
        .andExpect(status().isOk());
    mvc.perform(body(patch(RULE, rule), admin, Map.of("status", "ACTIVE")))
        .andExpect(status().isConflict());
    mvc.perform(auth(delete(RULE, rule), admin)).andExpect(status().isNoContent());
  }

  /** 两个独立请求竞争最后一个名额时，第二个请求必须等第一个事务结束。 */
  @Test
  @DisplayName("不同用户并发分配同一角色时不会超出基数上限")
  void serializesConcurrentCardinalityChanges() throws Exception {
    String admin = login("admin", CENTER);
    long department = department(admin, "并发授权部门");
    long first = user(admin, department, "rbac2-concurrent-first");
    long second = user(admin, department, "rbac2-concurrent-second");
    long role = role(admin, "单名额并发角色", List.of(), List.of());
    long rule = create(admin, RULES, Map.of("name", "限制并发人数", "type", "CARDINALITY",
        "relation", "USER_ROLE", "status", "ACTIVE", "memberIds", List.of(role), "limit", 1));
    long adminId = db.queryForObject("select id from sys_user where username='admin'", Long.class);
    CountDownLatch validated = new CountDownLatch(1);
    CountDownLatch commit = new CountDownLatch(1);
    try (ExecutorService jobs = Executors.newFixedThreadPool(2)) {
      Future<?> firstGrant = jobs.submit(() -> transactions.executeWithoutResult(transaction -> {
        authorization.replace(new SessionUser(adminId, "admin", "总管理员", null, "TOTAL_ADMIN"), first, List.of(role));
        validated.countDown();
        await(commit);
      }));
      try {
        await(validated);
        Future<MvcResult> secondGrant = jobs.submit(() -> mvc.perform(body(put(USER_ROLES, second), admin,
            Map.of("roleIds", List.of(role)))).andReturn());
        try {
          MvcResult response = secondGrant.get(700, TimeUnit.MILLISECONDS);
          assertThat(response.getResponse().getStatus()).isEqualTo(409);
        } catch (TimeoutException waitingForFirstCommit) {
          commit.countDown();
          assertThat(secondGrant.get(10, TimeUnit.SECONDS).getResponse().getStatus()).isEqualTo(409);
        }
        commit.countDown();
        firstGrant.get(10, TimeUnit.SECONDS);
        mvc.perform(auth(get(RULE, rule), admin)).andExpect(status().isOk())
            .andExpect(jsonPath("$.usage.used").value(1));
      } finally {
        commit.countDown();
      }
    } finally {
      mvc.perform(auth(delete(RULE, rule), admin)).andExpect(status().isNoContent());
    }
  }

  private static void await(CountDownLatch latch) {
    try {
      assertThat(latch.await(10, TimeUnit.SECONDS)).isTrue();
    } catch (InterruptedException error) {
      Thread.currentThread().interrupt();
      throw new AssertionError(error);
    }
  }

  /** 应用删除同时清理目录，已关联权限的删除请求保持原配置。 */
  @Test
  @DisplayName("应用和权限删除遵循引用约束")
  void deletesUnusedApplicationCatalog() throws Exception {
    String admin = login("admin", CENTER);
    long app = create(admin, APPS, Map.of("name", "待删除应用", "code", "deletion-fixture"));
    String catalog = APPS + "/" + app + "/permissions";
    long permission = create(admin, catalog,
        Map.of("name", "测试菜单", "code", "fixture:read", "type", "MENU"));
    long role = role(admin, "待删除引用角色", List.of(permission), List.of());
    mvc.perform(auth(delete(catalog + "/{id}", permission), admin)).andExpect(status().isConflict());
    mvc.perform(auth(delete(APP, app), admin)).andExpect(status().isConflict());
    mvc.perform(auth(delete(ROLES + "/{id}", role), admin)).andExpect(status().isNoContent());
    mvc.perform(auth(delete(catalog + "/{id}", permission), admin)).andExpect(status().isNoContent());
    mvc.perform(auth(delete(APP, app), admin)).andExpect(status().isNoContent());
    assertThat(db.queryForObject("select count(*) from sys_application where id=?", Long.class, app)).isZero();
    assertThat(db.queryForObject("select count(*) from sys_permission where application_id=?", Long.class, app))
        .isZero();
  }

  /** 权限基数统计直接配置，继承角色不额外占用名额。 */
  @Test
  @DisplayName("T20 权限直接配置达到上限时仍允许继承")
  void permissionCardinalityCountsDirectGrantsOnly() throws Exception {
    String admin = login("admin", CENTER);
    long app = create(admin, APPS, Map.of("name", "名额应用", "code", "direct-count-fixture"));
    long permission = create(admin, APPS + "/" + app + "/permissions",
        Map.of("name", "配置名额", "code", "fixture:limit", "type", "MENU"));
    long parent = role(admin, "占用权限名额的角色", List.of(permission), List.of());
    long rule = create(admin, RULES, Map.of("name", "配置权限上限", "type", "CARDINALITY",
        "relation", "ROLE_PERMISSION", "status", "ACTIVE", "memberIds", List.of(permission), "limit", 1));
    try {
      role(admin, "继承权限名额的角色", List.of(), List.of(parent));
      mvc.perform(body(post(ROLES), admin, roleInput("超出权限名额的角色", List.of(permission), List.of())))
          .andExpect(status().isConflict()).andExpect(jsonPath("$.violations[0].actual").value(2));
      mvc.perform(auth(get(RULE, rule), admin)).andExpect(status().isOk())
          .andExpect(jsonPath("$.usage.used").value(1));
    } finally {
      mvc.perform(auth(delete(RULE, rule), admin)).andExpect(status().isNoContent());
    }
  }

  /** 同一用户的直接与继承角色共同参与组校验。 */
  @Test
  @DisplayName("T21、T22 角色互斥阻止冲突继承，共现允许整组授予或撤销")
  void validatesBothRoleGroupRules() throws Exception {
    String admin = login("admin", CENTER);
    long department = department(admin, "用户角色组部门");
    long user = user(admin, department, "rbac2-role-group");
    long first = role(admin, "角色组成员甲", List.of(), List.of());
    long second = role(admin, "角色组成员乙", List.of(), List.of());
    long mutex = create(admin, RULES, Map.of("name", "用户角色互斥", "type", "MUTUAL_EXCLUSION",
        "relation", "USER_ROLE", "status", "ACTIVE", "memberIds", List.of(first, second)));
    try {
      mvc.perform(body(post(ROLES), admin, roleInput("冲突继承角色", List.of(), List.of(first, second))))
          .andExpect(status().isConflict());
      mvc.perform(body(put(USER_ROLES, user), admin, Map.of("roleIds", List.of(first, second))))
          .andExpect(status().isConflict());
    } finally {
      mvc.perform(auth(delete(RULE, mutex), admin)).andExpect(status().isNoContent());
    }

    long together = create(admin, RULES, Map.of("name", "用户角色共现", "type", "CO_OCCURRENCE",
        "relation", "USER_ROLE", "status", "ACTIVE", "memberIds", List.of(first, second)));
    try {
      long child = role(admin, "整组继承角色", List.of(), List.of(first, second));
      mvc.perform(body(put(USER_ROLES, user), admin, Map.of("roleIds", List.of(first))))
          .andExpect(status().isConflict()).andExpect(jsonPath("$.violations[0].missingMemberIds[0]").value(second));
      mvc.perform(body(put(USER_ROLES, user), admin, Map.of("roleIds", List.of(child))))
          .andExpect(status().isOk());
      mvc.perform(body(put(USER_ROLES, user), admin, Map.of("roleIds", List.of())))
          .andExpect(status().isOk());
    } finally {
      mvc.perform(auth(delete(RULE, together), admin)).andExpect(status().isNoContent());
    }
  }

  /** 权限组从角色的有效权限集合计算。 */
  @Test
  @DisplayName("T21、T22 互斥和共现约束包含继承权限")
  void validatesBothPermissionGroupRules() throws Exception {
    String admin = login("admin", CENTER);
    long app = create(admin, APPS, Map.of("name", "权限组应用", "code", "constraint-fixture"));
    String catalog = APPS + "/" + app + "/permissions";
    long first = create(admin, catalog, Map.of("name", "提交", "code", "fixture:submit", "type", "MENU"));
    long second = create(admin, catalog, Map.of("name", "审核", "code", "fixture:review", "type", "MENU"));
    long parent = role(admin, "只提交", List.of(first), List.of());
    long rule = create(admin, RULES, Map.of("name", "权限互斥", "type", "MUTUAL_EXCLUSION",
        "relation", "ROLE_PERMISSION", "status", "ACTIVE", "memberIds", List.of(first, second)));
    mvc.perform(body(post(ROLES), admin, roleInput("提交并审核", List.of(second), List.of(parent))))
        .andExpect(status().isConflict()).andExpect(jsonPath("$.code").value("CONSTRAINT_VIOLATION"));
    mvc.perform(auth(delete(RULE, rule), admin)).andExpect(status().isNoContent());
    mvc.perform(body(post(RULES), admin, Map.of("name", "权限共现", "type", "CO_OCCURRENCE",
            "relation", "ROLE_PERMISSION", "status", "ACTIVE", "memberIds", List.of(first, second))))
        .andExpect(status().isConflict());
  }

  /** 新应用的登录权限在目录中展示固定接口，且禁止修改固定编码。 */
  @Test
  @DisplayName("T05 应用权限树公开固定登录权限和 POST 登录接口")
  void exposesProtectedLoginPermissionInTheApplicationTree() throws Exception {
    String admin = login("admin", CENTER);
    long app = create(admin, APPS, Map.of("name", "登录权限目录", "code", "login-tree-fixture"));
    String catalog = APPS + "/" + app + "/permissions";
    MvcResult result = mvc.perform(auth(get(catalog), admin)).andExpect(status().isOk())
        .andExpect(jsonPath("$.status").value("ACTIVE"))
        .andExpect(jsonPath("$.loginPermission.code").value("application:login"))
        .andExpect(jsonPath("$.loginPermission.available").value(true))
        .andExpect(jsonPath("$.loginPermission.loginEndpoint.httpMethod").value("POST"))
        .andExpect(jsonPath("$.loginPermission.loginEndpoint.path").value("/auth/login")).andReturn();
    long loginId = response(result).path("loginPermission").path("id").asLong();
    mvc.perform(body(patch(catalog + "/{id}", loginId), admin, Map.of("code", "application:changed")))
        .andExpect(status().isBadRequest());
  }

  /** 登录权是目标应用有效权限，撤销后已签发令牌也不能继续访问。 */
  @Test
  @DisplayName("T05 登录权与已有会话实时校验")
  void enforcesApplicationLoginPermissionAndRevocation() throws Exception {
    String admin = login("admin", CENTER);
    long department = department(admin, "登录验证部门");
    long user = user(admin, department, "rbac2-app-login");
    long app = create(admin, APPS, Map.of("name", "独立登录应用", "code", "login-fixture"));
    mvc.perform(body(post(LOGIN), null, Map.of("username", "rbac2-app-login", "password", PASSWORD,
            "systems", List.of("login-fixture"))))
        .andExpect(status().isForbidden()).andExpect(jsonPath("$.code").value("APPLICATION_LOGIN_FORBIDDEN"));
    Long loginPermission = db.queryForObject(
        "select id from sys_permission where application_id=? and code='application:login'", Long.class, app);
    long role = role(admin, "登录应用角色", List.of(loginPermission), List.of());
    mvc.perform(body(put(USER_ROLES, user), admin, Map.of("roleIds", List.of(role))))
        .andExpect(status().isOk());
    String session = login("rbac2-app-login", "login-fixture");
    mvc.perform(auth(get("/auth/me"), session)).andExpect(status().isOk());
    mvc.perform(body(patch(APP, app), admin, Map.of("status", "DISABLED"))).andExpect(status().isOk());
    mvc.perform(auth(get("/auth/me"), session)).andExpect(status().isForbidden());
  }

  /** 停用应用后，已登记权限和接口仍能得到明确的拒绝结果。 */
  @Test
  @DisplayName("T05 停用应用后单项校验返回拒绝，未登记接口仍返回 404")
  void checksReturnDeniedForDisabledApplication() throws Exception {
    String session = disabledApplicationSession("disabled-check-mvc");
    mvc.perform(auth(get("/auth/permissions/application:login"), session))
        .andExpect(status().isOk()).andExpect(jsonPath("$.allowed").value(false));
    mvc.perform(auth(get("/auth/api-permissions/checkable"), session))
        .andExpect(status().isOk()).andExpect(jsonPath("$.allowed").value(false));
    mvc.perform(auth(get("/auth/api-permissions/unregistered"), session)).andExpect(status().isNotFound());
  }

  /** 为应用登记一个接口，签发用户令牌后停用应用。 */
  String disabledApplicationSession(String code) throws Exception {
    String admin = login("admin", CENTER);
    long department = department(admin, code);
    long userId = user(admin, department, code);
    long application = create(admin, APPS, Map.of("name", code, "code", code));
    long permission = db.queryForObject(
        "select id from sys_permission where application_id=? and code='application:login'", Long.class, application);
    create(admin, APPS + "/" + application + "/apis",
        Map.of("operationId", "checkable", "httpMethod", "GET", "path", "/checkable"));
    long role = role(admin, code, List.of(permission), List.of());
    mvc.perform(body(put(USER_ROLES, userId), admin, Map.of("roleIds", List.of(role))))
        .andExpect(status().isOk());
    String session = login(code, code);
    mvc.perform(body(patch(APP, application), admin, Map.of("status", "DISABLED"))).andExpect(status().isOk());
    return session;
  }

  /** 权限中心同样校验账号是否具备该应用的登录权。 */
  @Test
  @DisplayName("T05 权限中心登录权可以配置和撤销")
  void requiresPermissionCenterLoginGrant() throws Exception {
    String admin = login("admin", CENTER);
    long department = department(admin, "中心登录验证部门");
    long user = user(admin, department, "rbac2-center-login");
    mvc.perform(body(post(LOGIN), null, Map.of("username", "rbac2-center-login",
            "password", PASSWORD, "systems", List.of(CENTER))))
        .andExpect(status().isForbidden()).andExpect(jsonPath("$.code").value("APPLICATION_LOGIN_FORBIDDEN"));
    long role = role(admin, "中心登录验证角色", List.of(centerLoginPermission()), List.of());
    mvc.perform(body(put(USER_ROLES, user), admin, Map.of("roleIds", List.of(role))))
        .andExpect(status().isOk());
    String session = login("rbac2-center-login", CENTER);
    mvc.perform(body(put(USER_ROLES, user), admin, Map.of("roleIds", List.of())))
        .andExpect(status().isOk());
    mvc.perform(auth(get("/auth/me"), session)).andExpect(status().isForbidden());
  }

  private long centerLoginPermission() {
    return db.queryForObject("""
        select p.id from sys_permission p join sys_application a on p.application_id=a.id
        where a.code='permission-center' and p.code='application:login'
        """, Long.class);
  }

  /** 用户敏感字段可授权读取，持久化材料不包含原明文。 */
  @Test
  @DisplayName("T09、T30、T31 用户资料保护、完整性及删除")
  void protectsUserDataAndDetectsChanges() throws Exception {
    String admin = login("admin", CENTER);
    long department = department(admin, "资料验证部门");
    long user = create(admin, USERS, Map.of("username", "rbac2-protected", "name", "保密身份",
        "initialPassword", PASSWORD, "departmentId", department, "phone", "13800138000"));
    mvc.perform(auth(get(USER, user), admin)).andExpect(status().isOk())
        .andExpect(jsonPath("$.name").value("保密身份")).andExpect(jsonPath("$.phone").value("13800138000"));
    Map<String, Object> stored = db.queryForMap(
        "select name, name_ciphertext, phone_ciphertext, profile_mac, password_hash from sys_user where id=?", user);
    assertThat(stored.get("name")).isNotEqualTo("保密身份");
    assertThat(stored.get("name_ciphertext")).isInstanceOf(byte[].class);
    assertThat(stored.get("phone_ciphertext")).isInstanceOf(byte[].class);
    assertThat(stored.get("profile_mac")).isInstanceOf(byte[].class);
    assertThat((String) stored.get("password_hash")).startsWith("$2");
    db.update("update sys_user set profile_mac=? where id=?", new byte[32], user);
    mvc.perform(auth(get(USER, user), admin)).andExpect(status().is5xxServerError());
    db.update("update sys_user set profile_mac=? where id=?", stored.get("profile_mac"), user);
    mvc.perform(auth(delete(USER, user), admin)).andExpect(status().isNoContent());
    mvc.perform(auth(get(USER, user), admin)).andExpect(status().isNotFound());
  }

  /** 详情返回直接角色与有效权限。 */
  @Test
  @DisplayName("T06 授权详情和本人应用访问预览")
  void returnsAuthorizationDetailsAndAccessPreview() throws Exception {
    String admin = login("admin", CENTER);
    long department = department(admin, "明细验证部门");
    long user = user(admin, department, "rbac2-authorization-view");
    mvc.perform(auth(get(USER + "/authorization", user), admin)).andExpect(status().isOk())
        .andExpect(jsonPath("$.authorization.applications").isArray());
    mvc.perform(auth(get("/api/v1/me/application-access").param("applicationCode", CENTER), admin))
        .andExpect(status().isOk()).andExpect(jsonPath("$.loginAllowed").value(true));
  }

  /** 外部修改用户角色关系后，授权使用者不能获得该角色。 */
  @Test
  @DisplayName("T31 检测用户角色关系完整性失败")
  void rejectsChangedUserRoleRelations() throws Exception {
    String admin = login("admin", CENTER);
    long department = department(admin, "授权签名部门");
    long user = user(admin, department, "rbac2-acl-user");
    long role = role(admin, "签名校验角色", List.of(), List.of());
    long center = role(admin, "签名测试登录权", List.of(centerLoginPermission()), List.of());
    mvc.perform(body(put(USER_ROLES, user), admin, Map.of("roleIds", List.of(center))))
        .andExpect(status().isOk());
    String session = login("rbac2-acl-user", CENTER);
    db.update("insert into sys_user_role(user_id, role_id) values (?, ?)", user, role);
    try {
      mvc.perform(auth(get("/auth/me"), session)).andExpect(status().is5xxServerError());
      assertThat(db.queryForObject(
          "select count(*) from sys_operation_log where detail like '%DATA_INTEGRITY_FAILURE%'", Long.class))
          .isPositive();
    } finally {
      db.update("delete from sys_user_role where user_id=? and role_id=?", user, role);
    }
  }

  /** 外部修改角色权限关系后，不按更改后的权限授权。 */
  @Test
  @DisplayName("T31 检测角色权限关系完整性失败")
  void rejectsChangedRolePermissionRelations() throws Exception {
    String admin = login("admin", CENTER);
    long department = department(admin, "权限签名部门");
    long user = user(admin, department, "rbac2-acl-role");
    long role = role(admin, "权限签名角色", List.of(centerLoginPermission()), List.of());
    mvc.perform(body(put(USER_ROLES, user), admin, Map.of("roleIds", List.of(role))))
        .andExpect(status().isOk());
    String session = login("rbac2-acl-role", CENTER);
    long permission = db.queryForObject("select id from sys_permission where code='application:view'", Long.class);
    db.update("insert into sys_role_permission(role_id, permission_id) values (?, ?)", role, permission);
    try {
      mvc.perform(auth(get("/auth/permissions/application:view"), session)).andExpect(status().is5xxServerError());
    } finally {
      db.update("delete from sys_role_permission where role_id=? and permission_id=?", role, permission);
    }
  }

  /** 持久化的审计快照保护姓名，查询仍可检索姓名。 */
  @Test
  @DisplayName("T28、T29 审计用户姓名加密并可授权检索")
  void protectsAuditSnapshotNames() throws Exception {
    String admin = login("admin", CENTER);
    long department = department(admin, "审计验证部门");
    user(admin, department, "rbac2-audit-user");
    List<String> rawNames = db.queryForList(
        "select target_name from sys_operation_log_target where target_type='USER'", String.class);
    assertThat(rawNames).isNotEmpty().noneMatch("rbac2-audit-user"::equals);
    mvc.perform(auth(get("/api/v1/operation-logs").param("keyword", "rbac2-audit-user"), admin))
        .andExpect(status().isOk()).andExpect(jsonPath("$.total").value(1))
        .andExpect(jsonPath("$.items[0].targetNames[0]").value("rbac2-audit-user"));
  }

  /** 同一次授权快照使用缓存，撤销变更后重新计算。 */
  @Test
  @DisplayName("T32 高频权限查询命中 Redis，撤权后即刻返回最新结果")
  void reusesCachedCheckUntilAuthorizationChanges() throws Exception {
    String admin = login("admin", CENTER);
    long department = department(admin, "缓存检查部门");
    long user = user(admin, department, "rbac2-cached-user");
    long permission = db.queryForObject(
        "select id from sys_permission where code='application:view'", Long.class);
    long role = role(admin, "缓存检查角色", List.of(centerLoginPermission(), permission), List.of());
    mvc.perform(body(put(USER_ROLES, user), admin, Map.of("roleIds", List.of(role))))
        .andExpect(status().isOk());
    String session = login("rbac2-cached-user", CENTER);
    int writes = redis.writes();
    mvc.perform(auth(get("/auth/permissions/application:view"), session))
        .andExpect(status().isOk()).andExpect(jsonPath("$.allowed").value(true));
    assertThat(redis.writes()).isEqualTo(writes + 1);
    mvc.perform(auth(get("/auth/permissions/application:view"), session))
        .andExpect(status().isOk()).andExpect(jsonPath("$.allowed").value(true));
    assertThat(redis.writes()).isEqualTo(writes + 1);

    mvc.perform(body(put(ROLES + "/{id}", role), admin,
            roleInput("缓存检查角色", List.of(centerLoginPermission()), List.of())))
        .andExpect(status().isOk());
    mvc.perform(auth(get("/auth/permissions/application:view"), session))
        .andExpect(status().isOk()).andExpect(jsonPath("$.allowed").value(false));
  }

  @Test
  @DisplayName("RBAC2 OpenAPI 的 59 项操作均有路由映射")
  void mapsEveryRbac2Operation() throws Exception {
    RbacApiTest.assertDocumentedOperations(routes, "../docs/03-api/RBAC2-api.yaml",
        "docs/03-api/RBAC2-api.yaml", 59);
  }

  private long department(String token, String name) throws Exception {
    return create(token, DEPARTMENTS, json.createObjectNode().put("name", name).putNull("parentId"));
  }

  private long user(String admin, long department, String username) throws Exception {
    return create(admin, USERS, Map.of("username", username, "name", username, "initialPassword", PASSWORD,
        "departmentId", department));
  }

  private long role(String admin, String name, List<Long> permissions, List<Long> parents) throws Exception {
    return create(admin, ROLES, roleInput(name, permissions, parents));
  }

  private Map<String, Object> roleInput(String name, List<Long> permissions, List<Long> parents) {
    return Map.of("name", name, "description", "", "permissionIds", permissions, "inheritedRoleIds", parents);
  }

  String login(String username, String system) throws Exception {
    MvcResult result = mvc.perform(body(post(LOGIN), null,
            Map.of("username", username, "password", PASSWORD, "systems", List.of(system))))
        .andExpect(status().isOk()).andReturn();
    return response(result).path("accessToken").asText();
  }

  private long create(String token, String path, Object payload) throws Exception {
    MvcResult result = mvc.perform(body(post(path), token, payload)).andExpect(status().isCreated()).andReturn();
    JsonNode data = response(result);
    return (USERS.equals(path) ? data.path("user") : data).path("id").longValue();
  }

  private JsonNode response(MvcResult result) throws Exception {
    return json.readTree(result.getResponse().getContentAsByteArray());
  }

  private MockHttpServletRequestBuilder body(MockHttpServletRequestBuilder request, String token,
      Object value) throws Exception {
    return auth(request, token).contentType(MediaType.APPLICATION_JSON).content(json.writeValueAsBytes(value));
  }

  MockHttpServletRequestBuilder auth(MockHttpServletRequestBuilder request, String token) {
    return token == null ? request : request.header("Authorization", "Bearer " + token);
  }
}
