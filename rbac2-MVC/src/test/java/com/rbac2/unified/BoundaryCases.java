package com.rbac2.unified;

import static com.rbac2.unified.MvcContract.*;
import static org.assertj.core.api.Assertions.assertThat;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

interface BoundaryCases extends ContractFixture {
  @Test
  @DisplayName("BE-COM-06 权限名和约束名均须含非空白字符，最多 24 个字符")
  default void nameBounds() throws Exception {
    var c = client();
    String permissions = APPS + "/" + c.application("names") + "/permissions";
    verifyName(c, permissions, permission("read", "BUTTON", null));
    var rule = new HashMap<String, Object>();
    rule.put("kind", "CARDINALITY");
    rule.put("targetType", "UR");
    rule.put("memberId", c.newRole("受限角色"));
    rule.put("maxCount", 2);
    verifyName(c, RULES, rule);
  }

  private static void verifyName(MvcContract c, String path, Map<String, Object> input) throws Exception {
    var before = c.get(path);
    for (String name : List.of("", " ".repeat(24), "名".repeat(25))) {
      input.put("name", name);
      c.reject("POST", path, input, 400);
      assertThat(c.get(path)).isEqualTo(before);
    }
    input.put("name", "名");
    String uri = path + "/" + c.create(path, input);
    assertThat(c.get(uri).required("name").asText()).isEqualTo("名");
    for (int length : List.of(23, 24)) {
      input.put("name", "名".repeat(length));
      c.put(uri, input);
      assertThat(c.get(uri).required("name").asText()).isEqualTo(input.get("name"));
    }
    var saved = c.get(uri);
    for (String name : List.of("", " ".repeat(24), "名".repeat(25))) {
      input.put("name", name);
      c.reject("PUT", uri, input, 400);
      assertThat(c.get(uri)).isEqualTo(saved);
    }
  }

  @Test
  @DisplayName("BE-COM-01、BE-R4-01、BE-R5-01、BE-R7-01 管理接口拒绝无凭据、无效凭据和已注销的会话")
  default void missingAuthentication() throws Exception {
    var c = client();
    c.call(c.token, "POST", "/auth/logout", null, 204);
    String expired = c.login("admin", CENTER);
    c.db.update("update sys_session set expires_at=timestamp '2000-01-01 00:00:00'");
    for (String bearer : new String[]{null, "invalid", c.token, expired}) {
      for (String path : List.of(DEPS, USERS, ROLES, APPS, RULES, APPS + "/1/permissions", APPS + "/1/apis")) {
        for (String method : List.of("GET", "POST", "PUT", "DELETE")) {
          String uri = method.equals("PUT") || method.equals("DELETE") ? path + "/1" : path;
          var error = c.call(bearer, method, uri, null, 401);
          assertThat(error.required("code").asText()).isEqualTo("UNAUTHENTICATED");
        }
        c.call(bearer, "GET", path + "/1", null, 401);
      }
      protectedOperations(c, bearer, 401);
    }
  }

  private static void protectedOperations(MvcContract c, String token, int code) throws Exception {
    for (String path : List.of(USERS, APPS)) {
      c.call(token, "PATCH", path + "/1/status", null, code);
    }
    c.call(token, "PUT", USERS + "/1/roles", null, code);
    c.call(token, "POST", API + "user-role-assignments", null, code);
    c.call(token, "GET", USERS + "/1/authorization", null, code);
    if (code == 401) {
      c.call(token, "GET", API + "me/permissions", null, code);
      c.call(token, "GET", API + "me/application-access", null, code);
    }
  }

  private static void forbiddenOperations(MvcContract c, String token) throws Exception {
    for (String path : List.of(DEPS, USERS, APPS)) {
      c.call(token, "GET", path, null, 403);
      c.call(token, "POST", path, null, 403);
      for (String method : List.of("GET", "PUT", "DELETE")) {
        c.call(token, method, path + "/1", null, 403);
      }
    }
    protectedOperations(c, token, 403);
  }

  @Test
  @DisplayName("BE-R4-02、BE-R5-02、BE-R7-02 其他应用的会话不能进入权限管理端")
  default void otherApplication() throws Exception {
    var c = client();
    long app = c.application("course");
    long login = c.create(APPS + "/" + app + "/permissions", permission("application:login", "BUTTON", null));
    long id = c.create(USERS, registration("multi", 1));
    c.assign(id, 1L, c.newRole("课程登录", login));
    String bearer = c.login("multi", "course");
    forbiddenOperations(c, bearer);
    c.call(bearer, "GET", API + "me/permissions", null, 403);
    c.call(bearer, "GET", API + "me/application-access?applicationCode=course", null, 403);
  }

  @Test
  @DisplayName("BE-COM-02、BE-R4-04、BE-R4-05、BE-R5-04、BE-R5-07、BE-R5a-10、BE-R7-04、BE-R7-06 主键、分页和筛选参数越界时返回 400")
  default void badInput() throws Exception {
    var c = client();
    for (String path : List.of(DEPS, USERS, ROLES, APPS, RULES, APPS + "/1/permissions", APPS + "/1/apis")) {
      for (String id : List.of("0", "-1", "abc", "9223372036854775808")) {
        c.reject("GET", path + "/" + id, null, 400);
        c.reject("DELETE", path + "/" + id, null, 400);
        if (path.equals(DEPS)) {
          c.reject("PUT", path + "/" + id, Map.of("name", "部门", "parentId", 1), 400);
        }
        if (path.equals(APPS) || path.equals(USERS)) {
          c.reject("PUT", path + "/" + id, path.equals(USERS) ? user("valid", 1) : Map.of("name", "教学"), 400);
          c.reject("PATCH", path + "/" + id + "/status", Map.of("status", "DISABLED"), 400);
        }
        if (path.equals(USERS)) {
          c.reject("PUT", path + "/" + id + "/roles", Map.of("roleIds", List.of(1)), 400);
          c.reject("GET", path + "/" + id + "/authorization", null, 400);
        }
      }
      c.reject("POST", path, null, 400);
      c.reject("PUT", path + "/1", null, 400);
    }
    c.reject("PATCH", APPS + "/1/status", null, 400);
    c.reject("PATCH", USERS + "/1/status", null, 400);
    c.reject("PUT", USERS + "/1/roles", null, 400);
    c.reject("POST", API + "user-role-assignments", null, 400);
    for (String path : List.of(USERS, ROLES, RULES, APPS + "/1/apis")) {
      for (String query : List.of("page=0", "pageSize=0", "pageSize=101", "page=-1", "pageSize=-1")) {
        c.reject("GET", path + "?" + query, null, 400);
      }
      for (int size : List.of(1, 100)) {
        var page = c.get(path + "?page=1&pageSize=" + size);
        assertThat(page.required("pageSize").asInt()).isEqualTo(size);
      }
    }
  }

  @Test
  @DisplayName("BE-COM-03、BE-R4b-03、BE-R4f-07、BE-R5-05、BE-R7-05 合法编号无对应资源")
  default void missingResource() throws Exception {
    var c = client();
    var departments = c.get(DEPS);
    c.reject("PUT", APPS + "/99999", Map.of("name", "教学"), 404);
    c.reject("PUT", USERS + "/99999", user("ghost", 1), 404);
    c.reject("GET", USERS + "/99999/authorization", null, 404);
    c.reject("PUT", USERS + "/99999/roles", Map.of("roleIds", List.of()), 404);
    for (String path : List.of(APPS, USERS)) {
      c.reject("PATCH", path + "/99999/status", Map.of("status", "DISABLED"), 404);
    }
    for (String path : List.of(DEPS, USERS, ROLES, APPS, RULES, APPS + "/1/permissions", APPS + "/1/apis")) {
      for (String method : List.of("GET", "DELETE")) {
        var error = c.reject(method, path + "/99999", null, 404);
        assertThat(error.required("code").asText()).isEqualTo("NOT_FOUND");
      }
    }
    assertThat(c.get(DEPS)).isEqualTo(departments);
  }

  @Test
  @DisplayName("BE-R4-03、BE-R5-03、BE-R5k-01、BE-R5l-01、BE-R7-03 本人查询和预览随授权生效，管理操作仍被拒绝")
  default void leastPrivilege() throws Exception {
    MvcContract c = client();
    long id = c.create(USERS, registration("reader", 1));
    long login = c.newRole("普通成员", 1L);
    c.assign(id, login);
    String user = c.login("reader", CENTER);
    assertOwnAccessDenied(c, user);

    c.assign(id, login, c.newRole("本人查询", VIEW_OWN));
    forbiddenOperations(c, user);
    for (String path : List.of(ROLES, RULES)) {
      c.call(user, "GET", path, null, 403);
    }
    assertThat(c.call(user, "GET", API + "me/permissions", null, 200).required("permissions"))
        .extracting(grant -> grant.required("code").asText())
        .containsExactlyInAnyOrder("application:login", "permission:viewOwn");
    for (String session : List.of(c.token, user)) {
      var result = c.call(session, "GET", API + "me/application-access?applicationCode=" + CENTER, null, 200);
      var permitted = c.call(session, "GET", "/auth/api-permissions", null, 200);
      assertThat(result.required("loginAllowed").booleanValue()).isTrue();
      assertThat(result.required("operationIds")).containsExactlyInAnyOrderElementsOf(permitted.required("operationIds"));
      if (session.equals(user)) {
        assertThat(result.required("operationIds")).extracting(value -> value.asText())
            .contains("getIdentityCurrentUser", "getMyAuthorization", "previewMyAccess")
            .doesNotContain("listUsers", "createRole");
      }
    }
    c.assign(id, login);
    assertOwnAccessDenied(c, user);
  }

  /** 仅有登录权限的会话仍能查询当前身份，但不能使用两个本人接口。 */
  private static void assertOwnAccessDenied(MvcContract c, String user) throws Exception {
    assertThat(c.call(user, "GET", "/auth/me", null, 200).required("permissions"))
        .extracting(value -> value.asText()).containsExactly("application:login");
    for (String path : List.of("me/permissions", "me/application-access?applicationCode=" + CENTER)) {
      assertThat(c.call(user, "GET", API + path, null, 403).required("code").asText()).isEqualTo("FORBIDDEN");
    }
  }

  @Test
  @DisplayName("BE-COM-04 已有用户时跳过管理员初始化，已撤销的管理权限不会恢复")
  default void administratorBootstrap() throws Exception {
    MvcContract c = client();
    assertThat(c.get(USERS).required("items")).singleElement().satisfies(account -> {
      assertThat(account.required("username").asText()).isEqualTo("admin");
      assertThat(account.required("departmentId").asLong()).isEqualTo(1L);
      assertThat(account.required("roleIds")).extracting(id -> id.asLong()).containsExactly(1L);
    });
    List<Long> initial = c.get(APPS + "/1/permissions").valueStream()
        .map(permission -> permission.required("id").asLong()).toList();
    assertThat(c.get(ROLES + "/1").required("permissionIds")).extracting(id -> id.asLong())
        .containsExactlyInAnyOrderElementsOf(initial);

    // 改名后库中仍有用户，不能因找不到 admin 就重新创建管理员。
    c.put(USERS + "/1", user("existing", 1));
    c.put(ROLES + "/1", role("管理员", List.of(), List.of(1L, VIEW_OWN)));
    c.admin.run(null);
    assertThat(c.users.count()).isOne();
    assertThat(c.get("/auth/me").required("no").asText()).isEqualTo("existing");
    assertThat(c.get("/auth/me").required("permissions")).extracting(code -> code.asText())
        .containsExactlyInAnyOrder("application:login", "permission:viewOwn");
    assertThat(c.reject("GET", USERS, null, 403).required("code").asText()).isEqualTo("FORBIDDEN");
  }

  @Test
  @DisplayName("BE-COM-05 五类资源重复启停不反转状态，编辑停用对象不会启用")
  default void repeatedStatus() throws Exception {
    MvcContract c = client();
    long userId = c.create(USERS, registration("before", 1));
    String app = APPS + "/" + c.application("status");
    String catalog = app + "/permissions";
    long permissionId = c.create(catalog, permission("before", "BUTTON", null));
    long roleId = c.newRole("原角色");
    long ruleId = c.create(RULES, Map.of("name", "原规则", "kind", "CARDINALITY",
        "targetType", "UR", "memberId", roleId, "maxCount", 1));

    verifyStatusChanges(c, USERS + "/" + userId, "username", user("after", 1));
    verifyStatusChanges(c, app, "name", Map.of("name", "修改后的应用"));
    verifyStatusChanges(c, catalog + "/" + permissionId, "code", permission("after", "BUTTON", null));
    verifyStatusChanges(c, ROLES + "/" + roleId, "name", role("新角色", List.of(), List.of()));
    verifyStatusChanges(c, RULES + "/" + ruleId, "name", Map.of("name", "新规则", "kind", "CARDINALITY",
        "targetType", "UR", "memberId", roleId, "maxCount", 2));
  }

  /** 同时检查状态变更的响应和重新读取的持久化结果。 */
  private static void verifyStatusChanges(MvcContract c, String path, String field, Map<String, ?> edit) throws Exception {
    assertThat(c.get(path).required("status").asText()).isEqualTo("ACTIVE");
    c.status(path, "DISABLED");
    c.status(path, "DISABLED");
    assertThat(c.get(path).required("status").asText()).isEqualTo("DISABLED");
    assertThat(c.put(path, edit).required("status").asText()).isEqualTo("DISABLED");
    var saved = c.get(path);
    assertThat(saved.required("status").asText()).isEqualTo("DISABLED");
    assertThat(saved.required(field).asText()).isEqualTo(edit.get(field));
    c.status(path, "ACTIVE");
    c.status(path, "ACTIVE");
    assertThat(c.get(path).required("status").asText()).isEqualTo("ACTIVE");
  }

  @Test
  @DisplayName("BE-R5h-10 停用用户可分配停用角色，双方均启用时授权才生效")
  default void assignDisabledRole() throws Exception {
    MvcContract c = client();
    long userId = c.create(USERS, registration("inactive", 1));
    long roleId = c.newRole("登录角色", 1L);
    String user = USERS + "/" + userId;
    String role = ROLES + "/" + roleId;
    c.status(user, "DISABLED");
    c.status(role, "DISABLED");
    c.assign(userId, roleId);
    assertThat(c.get(user).required("status").asText()).isEqualTo("DISABLED");
    assertThat(c.get(role).required("status").asText()).isEqualTo("DISABLED");
    assertThat(c.get(user).required("roleIds")).extracting(id -> id.asLong()).containsExactly(roleId);
    verifyDirectGrant(c, user, false);

    c.status(user, "ACTIVE");
    verifyDirectGrant(c, user, false);
    c.status(user, "DISABLED");
    c.status(role, "ACTIVE");
    verifyDirectGrant(c, user, false);
    c.status(user, "ACTIVE");
    verifyDirectGrant(c, user, true);
    c.login("inactive", CENTER);
  }

  /** 管理端始终可见直接分配及其权限，实际生效状态随用户和角色的状态变化。 */
  private static void verifyDirectGrant(MvcContract c, String user, boolean effective) throws Exception {
    String path = user + "/authorization";
    assertThat(c.get(path).required("roles")).singleElement().satisfies(grant -> {
      assertThat(grant.required("direct").booleanValue()).isTrue();
      assertThat(grant.required("effective").booleanValue()).isEqualTo(effective);
    });
    assertThat(c.get(path).required("permissions")).singleElement().satisfies(grant -> {
      assertThat(grant.required("code").asText()).isEqualTo("application:login");
      assertThat(grant.required("effective").booleanValue()).isEqualTo(effective);
    });
  }

  @Test
  @DisplayName("BE-COM-07 不支持的请求方法、内容类型和损坏的 JSON 分别返回 405、415、400")
  default void requestFormatErrors() throws Exception {
    var c = client();
    var method = c.reject("PUT", "/auth/login", null, 405);
    assertThat(method.required("code").asText()).isEqualTo("INVALID_INPUT");
    // 直接发出原始请求，避免测试客户端统一的 JSON 序列化掩盖格式错误。
    for (var test : Map.of("text/plain", 415, "application/json", 400).entrySet()) {
      var request = org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post("/auth/login")
          .contentType(test.getKey()).content("{");
      var response = c.http.perform(request).andReturn().getResponse();
      assertThat(response.getStatus()).isEqualTo(test.getValue());
      var error = c.json.readTree(response.getContentAsByteArray());
      assertThat(error.required("status").asInt()).isEqualTo(test.getValue());
      assertThat(error.required("code").asText()).isEqualTo("INVALID_INPUT");
    }
    assertThat(c.db.queryForObject("select count(*) from sys_session", Integer.class)).isOne();
  }
}
