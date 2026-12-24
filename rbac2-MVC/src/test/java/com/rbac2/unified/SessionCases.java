package com.rbac2.unified;

import static com.rbac2.unified.MvcContract.*;
import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.CALLS_REAL_METHODS;
import static org.mockito.Mockito.mockStatic;

import com.nimbusds.jwt.SignedJWT;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.time.Instant;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

interface SessionCases extends ContractFixture {
  @Test
  @DisplayName("BE-R1-01、BE-R15-01 注销立即拒绝原会话，保留其他会话")
  default void logoutRevokesOnlyCurrentSession() throws Exception {
    var c = client();
    String another = c.login("admin", CENTER);
    assertThat(c.get("/auth/me").required("no").asText()).isEqualTo("admin");
    c.call(c.token, "POST", "/auth/logout", null, 204);
    c.call(c.token, "GET", "/auth/me", null, 401);
    c.call(another, "GET", "/auth/me", null, 200);
  }

  @Test
  @DisplayName("BE-R1-02 密码错误或目标数量不合法不得产生会话")
  default void rejectLogin() throws Exception {
    var c = client();
    String count = "select count(*) from sys_session";
    int before = c.db.queryForObject(count, Integer.class);
    c.call(null, "POST", "/auth/login", Map.of("username", "admin", "password", "wrong",
        "systems", List.of(CENTER)), 401);
    for (var apps : List.of(List.of(), List.of(CENTER, "course"))) {
      c.call(null, "POST", "/auth/login", Map.of("username", "admin", "password", PASSWORD,
          "systems", apps), 400);
    }
    assertThat(c.db.queryForObject(count, Integer.class)).isEqualTo(before);
  }

  @Test
  @DisplayName("BE-R2-01、BE-R15-01 当前身份排除敏感字段")
  default void identity() throws Exception {
    var c = client();
    var me = c.get("/auth/me");
    assertThat(me.required("name").asText()).isEqualTo("管理员");
    assertThat(me.required("no").asText()).isEqualTo("admin");
    assertThat(me.required("permissions")).contains(c.json.getNodeFactory().textNode("application:login"));
    assertThat(me.has("phone") || me.has("password")).isFalse();
  }

  @Test
  @DisplayName("BE-R2-02、BE-R15-01 检查有效和未登记的权限")
  default void permissionDecision() throws Exception {
    var c = client();
    assertThat(c.get("/auth/permissions/application:login").required("allowed").booleanValue()).isTrue();
    assertThat(c.get("/auth/permissions/absent").required("allowed").booleanValue()).isFalse();
  }

  @Test
  @DisplayName("BE-R2-03、BE-R15-01 接口列表与单项判断一致")
  default void apiDecision() throws Exception {
    var c = client();
    assertThat(c.get("/auth/api-permissions").required("operationIds"))
        .contains(c.json.getNodeFactory().textNode("listUsers"));
    assertThat(c.get("/auth/api-permissions/listUsers").required("allowed").booleanValue()).isTrue();
    assertThat(c.get("/auth/api-permissions/missing").required("allowed").booleanValue()).isFalse();
  }

  @Test
  @DisplayName("BE-R2-04 标识长度与字符边界")
  default void identifierBounds() throws Exception {
    var c = client();
    for (var entry : Map.of("/auth/permissions/", 96, "/auth/api-permissions/", 128).entrySet()) {
      String max = entry.getKey() + "a".repeat(entry.getValue());
      assertThat(c.get(max).required("allowed").booleanValue()).isFalse();
      c.reject("GET", max + "a", null, 400);
      c.reject("GET", entry.getKey() + "bad!", null, 400);
    }
  }

  @Test
  @DisplayName("BE-R3-01 用户目录只返回直属成员")
  default void directory() throws Exception {
    var c = client();
    long parent = c.department("学部", 1);
    long child = c.department("教研室", parent);
    long id = c.create(USERS, registration("dean", parent));
    c.create(USERS, registration("teacher", child));
    var units = c.get("/auth/departments?parentId=" + parent);
    assertThat(units.at("/items/0/id").asLong()).isEqualTo(child);
    var page = c.get("/auth/departments/" + parent + "/users");
    assertThat(page.required("total").asLong()).isOne();
    assertThat(page.at("/items/0/no").asText()).isEqualTo("dean");
    var who = c.get("/auth/users/" + id);
    assertThat(who.required("name").asText()).isEqualTo("测试用户");
    assertThat(who.required("no").asText()).isEqualTo("dean");
  }

  @Test
  @DisplayName("BE-R1-03 会话到期前 1 毫秒可用，到期时及之后不再返回身份")
  default void sessionExpiry() throws Exception {
    var c = client();
    Instant expiry = SignedJWT.parse(c.token).getJWTClaimsSet().getExpirationTime().toInstant();
    Instant before = expiry.minusMillis(1);
    Instant after = expiry.plusMillis(1);
    // 只推进当前请求线程的会话校验时间，三次请求使用同一枚有效签名的令牌。
    try (var clock = mockStatic(Instant.class, CALLS_REAL_METHODS)) {
      clock.when(Instant::now).thenReturn(before);
      assertThat(c.get("/auth/me").required("no").asText()).isEqualTo("admin");
      for (Instant now : List.of(expiry, after)) {
        clock.when(Instant::now).thenReturn(now);
        var error = c.reject("GET", "/auth/me", null, 401);
        assertThat(error.required("code").asText()).isEqualTo("UNAUTHENTICATED");
        assertThat(error.has("permissions")).isFalse();
      }
    }
  }

  @Test
  @DisplayName("BE-R1-04 登录必填字段、用户名长度和唯一目标应用编码须合法")
  default void loginInputBounds() throws Exception {
    var c = client();
    var valid = Map.<String, Object>of("username", "admin", "password", PASSWORD, "systems", List.of(CENTER));
    for (String field : valid.keySet()) {
      var body = new HashMap<>(valid);
      body.remove(field);
      c.call(null, "POST", "/auth/login", body, 400);
      body.put(field, null);
      c.call(null, "POST", "/auth/login", body, 400);
    }
    for (String code : List.of("", "1app", "App", "a_b", "app ", "a".repeat(65))) {
      c.call(null, "POST", "/auth/login", Map.of("username", "admin", "password", PASSWORD,
          "systems", List.of(code)), 400);
    }
    for (var invalid : List.of(Map.of("username", ""), Map.of("username", "a".repeat(33)),
        Map.of("password", ""), Map.of("systems", java.util.Collections.singletonList(null)),
        Map.of("systems", List.of(CENTER, CENTER)), Map.of("systems", CENTER), Map.of("unknown", true))) {
      var body = new HashMap<>(valid);
      body.putAll(invalid);
      c.call(null, "POST", "/auth/login", body, 400);
    }
    assertThat(c.db.queryForObject("select count(*) from sys_session", Integer.class)).isOne();
  }

  @Test
  @DisplayName("BE-R1-05 未知账号或错密返回 401，凭据正确但应用或登录权限不可用返回 403")
  default void rejectedCredentialsAndAccess() throws Exception {
    var c = client();
    c.call(null, "POST", "/auth/login", Map.of("username", "unknown", "password", PASSWORD,
        "systems", List.of(CENTER)), 401);
    c.call(null, "POST", "/auth/login", Map.of("username", "admin", "password", "wrong",
        "systems", List.of("missing")), 401);
    var body = Map.of("username", "admin", "password", PASSWORD, "systems", List.of("course"));
    c.call(null, "POST", "/auth/login", body, 403);
    long id = c.application("course");
    c.call(null, "POST", "/auth/login", body, 403);
    String path = APPS + "/" + id + "/permissions";
    long login = c.create(path, permission("application:login", "BUTTON", null));
    c.call(null, "POST", "/auth/login", body, 403);
    c.assign(1L, 1L, c.newRole("接入应用登录", login));
    c.status(path + "/" + login, "DISABLED");
    c.call(null, "POST", "/auth/login", body, 403);
    assertThat(c.db.queryForObject("select count(*) from sys_session", Integer.class)).isOne();
    c.status(path + "/" + login, "ACTIVE");
    c.login("admin", "course");
  }

  @Test
  @DisplayName("BE-R1-06 合法长度边界签发单应用 Bearer 令牌，响应有效期为秒，数据库只存摘要")
  default void issuedSessionContract() throws Exception {
    var c = client();
    for (var lengths : Map.of(1, 1, 31, 63, 32, 64).entrySet()) {
      String name = "n".repeat(lengths.getKey());
      String code = "a".repeat(lengths.getValue());
      long app = c.application(code);
      long login = c.create(APPS + "/" + app + "/permissions", permission("application:login", "BUTTON", null));
      var registration = registration(name, 1L);
      registration.put("initialPassword", "x");
      long id = c.create(USERS, registration);
      c.assign(id, c.newRole("双应用登录" + id, 1L, login));
      var credentials = Map.of("username", name, "password", "x", "systems", List.of(code));
      long start = Instant.now().getEpochSecond();
      var response = c.call(null, "POST", "/auth/login", credentials, 200);
      assertThat(response.required("tokenType").asText()).isEqualTo("Bearer");
      assertThat(response.required("expiresIn").longValue()).isEqualTo(3600L);
      String issued = response.required("accessToken").asText();
      var claims = SignedJWT.parse(issued).getJWTClaimsSet();
      assertThat(claims.getSubject()).isEqualTo(Long.toString(id));
      assertThat(claims.getAudience()).containsExactly(code);
      assertThat(claims.getClaims()).doesNotContainKeys("roles", "permissions");
      assertThat(claims.getExpirationTime().toInstant().getEpochSecond())
          .isBetween(start + 3600, Instant.now().getEpochSecond() + 3600);
      byte[] stored = c.db.queryForObject("select token_hash from sys_session where user_id=? and application_id=?",
          byte[].class, id, app);
      assertThat(stored).isEqualTo(MessageDigest.getInstance("SHA-256").digest(issued.getBytes(StandardCharsets.UTF_8)));

      // 同一账号另开权限中心会话，退出接入应用只注销第一枚令牌。
      String center = c.call(null, "POST", "/auth/login", Map.of("username", name, "password", "x",
          "systems", List.of(CENTER)), 200).required("accessToken").asText();
      assertThat(center).isNotEqualTo(issued);
      c.call(issued, "POST", "/auth/logout", null, 204);
      c.call(issued, "GET", "/auth/me", null, 401);
      c.call(center, "GET", "/auth/me", null, 200);
    }
  }

  @Test
  @DisplayName("BE-R1-07 缓存命中仍检查账号状态，恢复后原会话可用，单独撤销登录权只阻止再次登录")
  default void activeSessionAndLoginGrant() throws Exception {
    var c = client();
    long user = c.create(USERS, registration("observer", 1));
    long login = c.newRole("独立登录", 1L);
    long read = c.newRole("独立查询", VIEW_OWN);
    c.assign(user, login, read);
    String token = c.login("observer", CENTER);
    String path = "/auth/permissions/permission:viewOwn";
    assertThat(c.call(token, "GET", path, null, 200).required("allowed").booleanValue()).isTrue();
    c.status(USERS + "/" + user, "DISABLED");
    c.call(token, "GET", path, null, 401);
    var body = Map.of("username", "observer", "password", PASSWORD, "systems", List.of(CENTER));
    c.call(null, "POST", "/auth/login", body, 403);
    c.status(USERS + "/" + user, "ACTIVE");
    c.call(token, "GET", path, null, 200);
    c.assign(user, read);
    c.call(null, "POST", "/auth/login", body, 403);
    assertThat(c.call(token, "GET", path, null, 200).required("allowed").booleanValue()).isTrue();
    assertThat(c.call(token, "GET", "/auth/permissions/application:login", null, 200)
        .required("allowed").booleanValue()).isFalse();
  }

  @Test
  @DisplayName("BE-R2-05 当前应用身份与接口清单去重，停用菜单后原令牌立即失去按钮和接口资格")
  default void applicationAccessSnapshot() throws Exception {
    var c = client();
    String app = APPS + "/" + c.application("grades");
    String permissions = app + "/permissions";
    long login = c.create(permissions, permission("application:login", "BUTTON", null));
    long menu = c.create(permissions, permission("grade:view", "MENU", null));
    long edit = c.create(permissions, permission("grade:edit", "BUTTON", menu));
    long other = c.create(permissions, permission("grade:delete", "BUTTON", menu));
    long parent = c.newRole("查询成绩", login, menu);
    long child = c.create(ROLES, role("编辑成绩", List.of(parent), List.of(edit)));
    long id = c.create(USERS, registration("teacher", 1));
    c.assign(id, child, parent, c.newRole("仅权限中心", VIEW_OWN));
    String token = c.login("teacher", "grades");
    var me = c.call(token, "GET", "/auth/me", null, 200);
    assertThat(me.required("subject").textValue()).isEqualTo(Long.toString(id));
    assertThat(me.required("roles")).extracting(item -> item.asText())
        .containsExactlyInAnyOrder("查询成绩", "编辑成绩", "仅权限中心");
    assertThat(me.required("permissions")).extracting(item -> item.asText())
        .containsExactlyInAnyOrder("application:login", "grade:view", "grade:edit");
    String list = "/auth/api-permissions";
    assertThat(c.call(token, "GET", list, null, 200).required("operationIds")).isEmpty();

    // 登记顺序与返回顺序相反，两个已持有权限指向同一接口时只返回一次。
    for (var entry : List.of(Map.entry("write", List.of(edit)), Map.entry("read", List.of(menu, edit)),
        Map.entry("remove", List.of(other)), Map.entry("unused", List.<Long>of()))) {
      c.create(app + "/apis", Map.of("operationId", entry.getKey(), "httpMethod", "GET",
          "path", "/" + entry.getKey(), "permissionIds", entry.getValue()));
    }
    assertThat(c.call(token, "GET", list, null, 200).required("operationIds"))
        .extracting(item -> item.asText()).containsExactly("read", "write");
    for (String op : List.of("write", "read", "remove", "unused", "missing", "READ")) {
      var result = c.call(token, "GET", list + "/" + op, null, 200);
      assertThat(result.required("operationId").asText()).isEqualTo(op);
      assertThat(result.required("allowed").booleanValue()).isEqualTo(op.equals("write") || op.equals("read"));
    }
    String check = "/auth/permissions/grade:";
    assertThat(c.call(token, "GET", check + "edit", null, 200).required("allowed").booleanValue()).isTrue();
    assertThat(c.call(token, "GET", check + "delete", null, 200).required("allowed").booleanValue()).isFalse();
    c.status(permissions + "/" + menu, "DISABLED");
    for (String query : List.of(check + "edit", check + "view", list + "/read", list + "/write")) {
      assertThat(c.call(token, "GET", query, null, 200).required("allowed").booleanValue()).isFalse();
    }
    assertThat(c.call(token, "GET", list, null, 200).required("operationIds")).isEmpty();
    assertThat(c.call(token, "GET", "/auth/me", null, 200).required("permissions"))
        .extracting(item -> item.asText()).containsExactly("application:login");
  }

  @Test
  @DisplayName("BE-R3-02 部门目录逐级查询，筛选不影响是否有下级，叶子和未知上级均返回空页")
  default void departmentDirectory() throws Exception {
    var c = client();
    long first = c.department("Math", 1L);
    long second = c.department("Physics", 1L);
    long leaf = c.department("Teaching", first);
    String path = "/auth/departments";
    var root = c.get(path);
    assertThat(root.required("total").asInt()).isOne();
    assertThat(root.at("/items/0/id").longValue()).isOne();
    assertThat(root.at("/items/0/hasChildren").booleanValue()).isTrue();
    var children = c.get(path + "?parentId=1");
    assertThat(children.required("items")).extracting(node -> node.required("id").longValue())
        .containsExactly(first, second);
    for (String key : List.of("aTH", Long.toString(first))) {
      var filtered = c.get(path + "?parentId=1&keyword=" + key);
      assertThat(filtered.required("total").asInt()).isOne();
      var item = filtered.at("/items/0");
      assertThat(item.required("code").textValue()).isEqualTo(Long.toString(first));
      assertThat(item.required("name").asText()).isEqualTo("Math");
      assertThat(item.required("parentId").longValue()).isOne();
      assertThat(item.required("hasChildren").booleanValue()).isTrue();
    }
    for (long parent : List.of(leaf, 99999L)) {
      var empty = c.get(path + "?parentId=" + parent);
      assertThat(empty.required("total").asLong()).isZero();
      assertThat(empty.required("items")).isEmpty();
    }
  }

  @Test
  @DisplayName("BE-R3-03 直属用户包含停用账号，姓名和用户名均可检索，删除后不能再按统一编号查询")
  default void directoryAccountLifecycle() throws Exception {
    var c = client();
    long department = c.department("信息系", 1L);
    String users = "/auth/departments/" + department + "/users";
    assertThat(c.get(users).required("items")).isEmpty();
    long id = c.create(USERS, registration("reader", department));
    c.status(USERS + "/" + id, "DISABLED");
    for (String key : List.of("EAD", "测试用")) {
      var page = c.get(users + "?keyword=" + key);
      assertThat(page.required("total").asLong()).isOne();
      var record = page.at("/items/0");
      assertThat(record.required("userId").textValue()).isEqualTo(Long.toString(id));
      assertThat(record.required("departmentId").longValue()).isEqualTo(department);
      assertThat(record.required("departmentName").asText()).isEqualTo("信息系");
      assertThat(record.required("no").asText()).isEqualTo("reader");
      assertThat(record.required("name").asText()).isEqualTo("测试用户");
    }
    String person = "/auth/users/" + id;
    assertThat(c.get(person)).isEqualTo(c.json.valueToTree(Map.of(
        "userId", Long.toString(id), "no", "reader", "name", "测试用户")));
    c.delete(USERS + "/" + id);
    c.reject("GET", person, null, 404);
    c.reject("GET", "/auth/users/99999", null, 404);
    c.reject("GET", "/auth/departments/99999/users", null, 404);
  }

  @Test
  @DisplayName("BE-R3-04 身份目录拒绝非法编号和越界参数，超出末页仍保留总数")
  default void directoryBounds() throws Exception {
    var c = client();
    String units = "/auth/departments";
    for (String id : List.of("0", "-1", "abc", "9223372036854775808")) {
      c.reject("GET", units + "?parentId=" + id, null, 400);
      c.reject("GET", units + "/" + id + "/users", null, 400);
      c.reject("GET", "/auth/users/" + id, null, 400);
    }
    for (String path : List.of(units, units + "/1/users")) {
      var first = c.get(path);
      assertThat(first.required("page").asLong()).isOne();
      assertThat(first.required("pageSize").asInt()).isEqualTo(20);
      assertThat(c.get(path + "?pageSize=100").required("items")).hasSize(1);
      var beyond = c.get(path + "?page=2&pageSize=1");
      assertThat(beyond.required("items")).isEmpty();
      assertThat(beyond.required("total").asLong()).isOne();
      for (int size : List.of(1, 127, 128)) {
        assertThat(c.get(path + "?keyword=" + "z".repeat(size)).required("total").asInt()).isZero();
      }
      for (String q : List.of("keyword=", "keyword=" + "z".repeat(129), "page=0", "pageSize=0", "pageSize=101")) {
        c.reject("GET", path + "?" + q, null, 400);
      }
    }
  }

  @Test
  @DisplayName("BE-R3-05 目录按接口授权，不受管理范围限制，撤权后原会话立即失去查询资格")
  default void directoryAuthorization() throws Exception {
    var c = client();
    long department = c.department("子部门", 1L);
    long user = c.create(USERS, registration("assistant", department));
    long login = c.newRole("登录", 1L);
    long read = c.newRole("用户目录", 17L);
    c.assign(user, login);
    String token = c.login("assistant", CENTER);
    List<String> paths = List.of("/auth/departments", "/auth/departments/1/users", "/auth/users/1");
    for (String path : paths) {
      c.call(null, "GET", path, null, 401);
      c.call(token, "GET", path, null, 403);
    }
    c.assign(user, login, read);
    for (String path : paths) {
      c.call(token, "GET", path, null, 200);
    }
    c.call(token, "GET", USERS + "/1", null, 403);
    c.assign(user, login);
    for (String path : paths) {
      c.call(token, "GET", path, null, 403);
    }
  }
}
