package com.rbac2.unified;

import static com.rbac2.unified.MvcContract.*;
import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

interface ApplicationCases extends ContractFixture {
  @Test
  @DisplayName("BE-R7a-01、BE-R7b-01、BE-R7b-02、BE-R7c-01、BE-R7c-02、BE-R7c-03、BE-R7c-04、BE-R7c-05、BE-R7d-01、BE-R7e-01、BE-R7f-01 登记、查询、改名和删除应用，停用后仍拒绝重复编码")
  default void applicationLifecycle() throws Exception {
    var c = client();
    for (int length : List.of(1, 63, 64)) {
      String code = length == 1 ? "a" : "a-1" + "x".repeat(length - 3);
      String name = "教".repeat(length);
      long id = c.create(APPS, Map.of("name", name, "code", code));
      String path = APPS + "/" + id;
      var before = c.get(path);
      assertThat(before.required("code").asText()).isEqualTo(code);
      assertThat(before.required("name").asText()).isEqualTo(name);
      assertThat(c.get(path + "/permissions")).isEmpty();
      c.call(null, "POST", "/auth/login", Map.of("username", "admin", "password", PASSWORD,
          "systems", List.of(code)), 403);
      for (String state : List.of("ACTIVE", "DISABLED")) {
        if (state.equals("DISABLED")) {
          c.status(path, state);
        }
        c.reject("POST", APPS, Map.of("code", code, "name", "副本"), 409);
        var saved = c.get(path);
        assertThat(saved.required("status").asText()).isEqualTo(state);
        assertThat(saved.required("name").asText()).isEqualTo(name);
        assertListedApplications(c, saved);
      }
      c.put(path, Map.of("name", "新".repeat(length)));
      var renamed = c.get(path);
      assertThat(c.get(APPS)).contains(renamed);
      assertThat(renamed.required("name").asText()).isEqualTo("新".repeat(length));
      assertThat(renamed.required("code").asText()).isEqualTo(code);
      assertThat(renamed.required("status").asText()).isEqualTo("DISABLED");
      c.delete(path);
      assertThat(c.get(APPS)).hasSize(1);
    }
  }

  @Test
  @DisplayName("BE-R7-07、BE-R7c-06、BE-R7c-07、BE-R7c-08、BE-R7c-09、BE-R7d-03、BE-R7d-04、BE-R7e-07、BE-R7e-08 拒绝越界名称、非法编码和跨操作字段")
  default void applicationInput() throws Exception {
    var c = client();
    for (String code : List.of("", "x".repeat(65), "1app", "App", "-app", "myApp", "my.app", "my_app", "my app", "a汉")) {
      c.reject("POST", APPS, Map.of("code", code, "name", "教学"), 400);
    }
    c.reject("POST", APPS, Map.of("name", "教学"), 400);
    c.reject("POST", APPS, c.json.createObjectNode().put("name", "教学").putNull("code"), 400);
    c.reject("POST", APPS, Map.of("name", "教学", "code", "app", "status", "DISABLED"), 400);
    c.reject("POST", APPS, Map.of("name", "教学", "code", "app", "id", 2), 400);
    c.reject("POST", APPS, Map.of("code", "valid"), 400);
    c.reject("POST", APPS, c.json.createObjectNode().putNull("name").put("code", "valid"), 400);
    c.reject("PUT", APPS + "/1", Map.of(), 400);
    c.reject("PUT", APPS + "/1", c.json.createObjectNode().putNull("name"), 400);
    assertThat(c.get(APPS)).hasSize(1);
    for (String name : List.of("", " ".repeat(64), "a".repeat(65))) {
      c.reject("POST", APPS, Map.of("code", "valid", "name", name), 400);
      c.reject("PUT", APPS + "/1", Map.of("name", name), 400);
    }
    String path = APPS + "/1";
    var old = c.get(path);
    c.reject("PUT", path, Map.of("name", "新名", "code", "replace"), 400);
    c.reject("PUT", path, Map.of("name", "新名", "status", "DISABLED"), 400);
    for (String key : List.of("name", "code")) {
      c.reject("PATCH", path + "/status", Map.of("status", "DISABLED", key, "other"), 400);
    }
    for (String state : List.of("active", "UNKNOWN")) {
      c.reject("PATCH", path + "/status", Map.of("status", state), 400);
    }
    c.reject("PATCH", path + "/status", Map.of(), 400);
    c.reject("PATCH", path + "/status", c.json.createObjectNode().putNull("status"), 400);
    assertThat(c.get(path)).isEqualTo(old);
  }

  @Test
  @DisplayName("BE-R5l-04、BE-R7e-02、BE-R7e-03、BE-R7e-04、BE-R7e-05、BE-R7f-02、BE-R7f-07 应用停用后原会话被拒，另一应用不受影响")
  default void appIsolation() throws Exception {
    var c = client();
    long id = c.application("course");
    String path = APPS + "/" + id;
    long login = c.create(path + "/permissions", permission("application:login", "BUTTON", null));
    c.reject("DELETE", path, null, 409);
    assertThat(c.get(path + "/permissions/" + login).required("code").asText()).isEqualTo("application:login");
    long view = c.create(path + "/permissions", permission("view", "BUTTON", null));
    long member = c.create(USERS, registration("multi", 1));
    c.assign(member, c.newRole("两应用", 1L, VIEW_OWN, login, view));
    String session = c.login("multi", "course");
    String other = c.login("multi", CENTER);
    c.call(session, "GET", "/auth/me", null, 200);
    c.reject("DELETE", path, null, 409);
    c.call(session, "GET", "/auth/me", null, 200);
    c.status(path, "DISABLED");
    c.call(session, "GET", "/auth/me", null, 401);
    c.call(other, "GET", "/auth/me", null, 200);
    var grants = c.call(other, "GET", API + "me/permissions", null, 200);
    assertThat(grants.required("permissions")).hasSize(2).extracting(p -> p.required("applicationId").asLong())
        .containsOnly(1L);
    c.call(null, "POST", "/auth/login", Map.of("username", "multi", "password", PASSWORD,
        "systems", List.of("course")), 403);
    var preview = c.call(other, "GET", API + "me/application-access?applicationCode=course", null, 200);
    assertThat(preview.required("loginAllowed").booleanValue()).isFalse();
    c.status(path, "ACTIVE");
    var resumed = c.call(c.login("multi", "course"), "GET", "/auth/me", null, 200);
    assertThat(resumed.required("permissions")).extracting(p -> p.asText()).contains("application:login", "view");
  }

  @Test
  @DisplayName("BE-R7a-02 一百零一个应用全部返回且不重复")
  default void allApplications() throws Exception {
    var c = client();
    for (int i = 1; i <= 100; i++) {
      c.db.update("insert into sys_application (code,name,status) values (?,?,'ACTIVE')", "course-" + i, "课程" + i);
    }
    assertThat(c.get(APPS)).hasSize(101).extracting(app -> app.required("id").asLong()).doesNotHaveDuplicates();
  }

  @Test
  @DisplayName("BE-R5j-09、BE-R5l-09、BE-R5l-10、BE-R5l-11 拒绝无效筛选条件，区分非法编码和应用不存在")
  default void previewInput() throws Exception {
    var c = client();
    String path = API + "me/application-access";
    c.reject("GET", path, null, 400);
    for (String code : List.of("", "a".repeat(65), "1app", "App", "a_b")) {
      c.reject("GET", path + "?applicationCode=" + code, null, 400);
    }
    for (String op : List.of("", "a".repeat(129), "a/b", ".", "..")) {
      c.reject("GET", path + "?applicationCode=" + CENTER + "&operationId=" + op, null, 400);
    }
    c.reject("GET", path + "?applicationCode=missing", null, 404);
    for (String app : List.of("0", "-1", "x")) {
      c.reject("GET", USERS + "/1/authorization?applicationId=" + app, null, 400);
      c.reject("GET", API + "me/permissions?applicationId=" + app, null, 400);
    }
  }

  @Test
  @DisplayName("BE-R5j-07、BE-R5k-05、BE-R5l-02、BE-R5l-03、BE-R5l-05、BE-R5l-06、BE-R5l-07、BE-R5l-08、BE-R5l-12、BE-R5l-13、BE-R7d-02 同名接口按应用判断，预览不签发会话")
  default void previewAccess() throws Exception {
    var c = client();
    String prefix = API + "me/application-access?applicationCode=";
    long id = c.create(USERS, registration("preview", 1));
    long first = c.application("a");
    String longCode = "b".repeat(64);
    long second = c.application(longCode);
    String a = APPS + "/" + first;
    String b = APPS + "/" + second;
    long loginA = c.create(a + "/permissions", permission("application:login", "BUTTON", null));
    long loginB = c.create(b + "/permissions", permission("application:login", "BUTTON", null));
    long edit = c.create(a + "/permissions", permission("edit", "BUTTON", null));
    long other = c.create(a + "/permissions", permission("other", "BUTTON", null));
    long unrelated = c.create(b + "/permissions", permission("edit", "BUTTON", null));
    String max = "x".repeat(128);
    long api = c.create(a + "/apis", Map.of("operationId", "edit", "httpMethod", "POST",
        "path", "/edit", "permissionIds", List.of(edit, other)));
    c.create(a + "/apis", Map.of("operationId", "x", "httpMethod", "GET", "path", "/x",
        "permissionIds", List.of(loginA)));
    c.create(b + "/apis", Map.of("operationId", "edit", "httpMethod", "POST", "path", "/edit",
        "permissionIds", List.of(unrelated)));
    c.create(b + "/apis", Map.of("operationId", max, "httpMethod", "GET", "path", "/x",
        "permissionIds", List.of(loginB)));
    long access = c.newRole("业务", 1L, VIEW_OWN, loginB, edit);
    long signIn = c.newRole("登录甲", loginA);
    c.assign(id, access, signIn);
    String session = c.login("preview", CENTER);
    for (int i = 0; i < 2; i++) {
      var result = c.call(session, "GET", prefix + "a&operationId=edit", null, 200);
      assertThat(result.has("accessToken")).isFalse();
      assertThat(result.required("loginAllowed").booleanValue()).isTrue();
      assertThat(result.required("operationIds")).extracting(item -> item.asText()).containsExactly("edit");
    }
    assertThat(c.db.queryForObject("select count(*) from sys_session where application_id=?", Integer.class, first)).isZero();
    var denied = c.call(session, "GET", prefix + longCode + "&operationId=edit", null, 200);
    assertThat(denied.required("loginAllowed").booleanValue()).isTrue();
    assertThat(denied.required("operationIds")).isEmpty();
    for (var pair : Map.of("a", "x", longCode, max).entrySet()) {
      var result = c.call(session, "GET", prefix + pair.getKey() + "&operationId=" + pair.getValue(), null, 200);
      assertThat(result.at("/operationIds/0").asText()).isEqualTo(pair.getValue());
    }
    for (long app : List.of(first, second)) {
      String query = "?applicationId=" + app;
      var own = c.call(session, "GET", API + "me/permissions" + query, null, 200);
      var managed = c.get(USERS + "/" + id + "/authorization" + query);
      for (var body : List.of(own, managed)) {
        assertThat(body.required("permissions")).isNotEmpty().allSatisfy(grant -> {
          assertThat(grant.required("applicationId").asLong()).isEqualTo(app);
          long source = grant.required("permissionId").asLong() == loginA ? signIn : access;
          assertThat(grant.at("/sources/0/roleId").asLong()).isEqualTo(source);
        });
      }
    }
    c.put(a, Map.of("name", "应用新名"));
    var linked = c.get(a + "/apis/" + api);
    assertThat(linked.required("applicationId").asLong()).isEqualTo(first);
    assertThat(linked.required("permissionIds")).extracting(item -> item.asLong()).containsExactlyInAnyOrder(edit, other);
    assertThat(c.get(a + "/permissions/" + edit).at("/apiIds/0").asLong()).isEqualTo(api);
    c.assign(id, access);
    for (String suffix : List.of("", "&operationId=edit")) {
      var result = c.call(session, "GET", prefix + "a" + suffix, null, 200);
      assertThat(result.required("loginAllowed").booleanValue()).isFalse();
      assertThat(result.required("operationIds")).extracting(item -> item.asText()).containsExactly("edit");
    }
  }

  @Test
  @DisplayName("BE-R7f-06 删除应用仅清理该应用的所有会话")
  default void removeApplicationSessions() throws Exception {
    var c = client();
    long id = c.application("cleanup");
    String app = APPS + "/" + id;
    long login = c.create(app + "/permissions", permission("application:login", "BUTTON", null));
    long role = c.newRole("可登录", 1L, login);
    long a = c.create(USERS, registration("student", 1));
    long b = c.create(USERS, registration("teacher", 1));
    c.assign(a, role);
    c.assign(b, role);
    String keep = c.login("student", CENTER);
    String first = c.login("student", "cleanup");
    String second = c.login("teacher", "cleanup");
    c.put(ROLES + "/" + role, role("可登录", List.of(), List.of(1L)));
    c.delete(app + "/permissions/" + login);
    String count = "select count(*) from sys_session where application_id=?";
    assertThat(c.db.queryForObject(count, Integer.class, id)).isEqualTo(2);
    c.delete(app);
    assertThat(c.db.queryForObject(count, Integer.class, id)).isZero();
    c.call(first, "GET", "/auth/me", null, 401);
    c.call(second, "GET", "/auth/me", null, 401);
    c.call(keep, "GET", "/auth/me", null, 200);
  }

  private static void assertListedApplications(MvcContract c, com.fasterxml.jackson.databind.JsonNode saved) throws Exception {
    var center = c.get(APPS + "/1");
    assertThat(center.required("id").asLong()).isOne();
    assertThat(center.required("code").asText()).isEqualTo(CENTER);
    assertThat(center.required("status").asText()).isEqualTo("ACTIVE");
    assertThat(c.get(APPS)).containsExactlyInAnyOrder(center, saved);
  }

  /** 同一角色跨应用持有权限，筛选授权详情时只缩小权限集合。 */
  @Test
  @DisplayName("BE-R5j-11 本人、管理端用户与角色按应用查授权，角色清单保留，应用不存在返回 404")
  default void filterAuthorizationByApplication() throws Exception {
    MvcContract c = client();
    long app = c.application("catalog");
    long view = c.create(APPS + "/" + app + "/permissions", permission("view", "BUTTON", null));
    long shared = c.newRole("跨应用", 1L, view);
    long self = c.newRole("查看本人权限", VIEW_OWN);
    long id = c.create(USERS, registration("reader", 1));
    c.assign(id, shared, self);
    String reader = c.login("reader", CENTER);
    String own = API + "me/permissions";
    for (String path : List.of(own, USERS + "/" + id + "/authorization", ROLES + "/" + shared + "/authorization")) {
      String token = path.equals(own) ? reader : c.token;
      com.fasterxml.jackson.databind.JsonNode all = c.call(token, "GET", path, null, 200);
      assertThat(all.required("permissions")).extracting(item -> item.required("applicationId").asLong())
          .containsOnly(1L, app);
      com.fasterxml.jackson.databind.JsonNode filtered =
          c.call(token, "GET", path + "?applicationId=" + app, null, 200);
      assertThat(filtered.required("permissions")).extracting(item -> item.required("permissionId").asLong())
          .containsExactly(view);
      if (!path.startsWith(ROLES)) {
        assertThat(filtered.required("roles")).isEqualTo(all.required("roles"));
        assertThat(filtered.required("roles")).extracting(item -> item.required("roleId").asLong())
            .containsExactlyInAnyOrder(shared, self);
      }
      c.call(token, "GET", path + "?applicationId=99999", null, 404);
    }
  }

  /** 分别检查登录按钮未登记、未授予、已授予但停用和恢复生效四种状态。 */
  @Test
  @DisplayName("BE-R7c-10 新应用权限与接口均为空，登录权限在本应用生效后才签发会话")
  default void activateLoginPermission() throws Exception {
    MvcContract c = client();
    long id = c.application("library");
    String path = APPS + "/" + id;
    assertThat(c.get(path + "/permissions")).isEmpty();
    assertThat(c.get(path + "/apis").required("items")).isEmpty();
    assertThat(c.get(path + "/apis").required("total").asInt()).isZero();
    Map<String, Object> login = Map.of("username", "admin", "password", PASSWORD, "systems", List.of("library"));
    c.call(null, "POST", "/auth/login", login, 403);
    long button = c.create(path + "/permissions", permission("application:login", "BUTTON", null));
    c.call(null, "POST", "/auth/login", login, 403);
    c.status(path + "/permissions/" + button, "DISABLED");
    c.assign(1L, 1L, c.newRole("借阅登录", button));
    c.call(null, "POST", "/auth/login", login, 403);
    String count = "select count(*) from sys_session where application_id=?";
    assertThat(c.db.queryForObject(count, Integer.class, id)).isZero();
    c.status(path + "/permissions/" + button, "ACTIVE");
    c.login("admin", "library");
    assertThat(c.db.queryForObject(count, Integer.class, id)).isOne();
  }

  /** 用同一个权限中心会话检查全部接口、未知标识和目标停用前后的预览结果。 */
  @Test
  @DisplayName("BE-R5l-14 预览去重升序，未登记标识不影响登录判断，应用恢复后原会话继续有效")
  default void previewSortedOperations() throws Exception {
    MvcContract c = client();
    long app = c.application("books");
    String path = APPS + "/" + app;
    long login = c.create(path + "/permissions", permission("application:login", "BUTTON", null));
    long view = c.create(path + "/permissions", permission("read", "BUTTON", null));
    for (String op : List.of("viewBook", "borrowBook")) {
      c.create(path + "/apis", Map.of("operationId", op, "httpMethod", "GET", "path", "/" + op,
          "permissionIds", List.of(login, view)));
    }
    long id = c.create(USERS, registration("reader", 1));
    c.assign(id, c.newRole("借阅人", 1L, VIEW_OWN, login, view));
    String center = c.login("reader", CENTER);
    String books = c.login("reader", "books");
    String preview = API + "me/application-access?applicationCode=books";
    assertThat(c.call(center, "GET", preview, null, 200).required("operationIds"))
        .extracting(item -> item.asText()).containsExactly("borrowBook", "viewBook");
    com.fasterxml.jackson.databind.JsonNode unknown =
        c.call(center, "GET", preview + "&operationId=missing", null, 200);
    assertThat(unknown.required("loginAllowed").booleanValue()).isTrue();
    assertThat(unknown.required("operationIds")).isEmpty();

    c.status(path, "DISABLED");
    c.call(books, "GET", "/auth/me", null, 401);
    com.fasterxml.jackson.databind.JsonNode inactive = c.call(center, "GET", preview, null, 200);
    assertThat(inactive.required("loginAllowed").booleanValue()).isFalse();
    assertThat(inactive.required("operationIds")).isEmpty();
    c.status(path, "ACTIVE");
    c.call(books, "GET", "/auth/me", null, 200);
    assertThat(c.call(center, "GET", preview, null, 200).required("operationIds"))
        .extracting(item -> item.asText()).containsExactly("borrowBook", "viewBook");
    assertThat(c.db.queryForObject("select count(*) from sys_session where application_id=?", Integer.class, app))
        .isOne();
  }
}
