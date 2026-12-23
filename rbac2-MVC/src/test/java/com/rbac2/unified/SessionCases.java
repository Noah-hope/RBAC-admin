package com.rbac2.unified;

import static com.rbac2.unified.MvcContract.*;
import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.CALLS_REAL_METHODS;
import static org.mockito.Mockito.mockStatic;

import com.nimbusds.jwt.SignedJWT;
import java.time.Instant;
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
}
