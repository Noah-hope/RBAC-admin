package com.rbac2.unified;

import static com.rbac2.unified.MvcContract.*;
import static org.assertj.core.api.Assertions.assertThat;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

interface RoleCases extends ContractFixture {
  @Test
  @DisplayName("BE-R6-01 首尾空白、停用占名与删除后复用")
  default void roleLifecycle() throws Exception {
    var c = client();
    long id = c.newRole("讲师");
    String path = ROLES + "/" + id;
    c.status(path, "DISABLED");
    c.reject("POST", ROLES, role(" 讲师 ", List.of(), List.of()), 409);
    var result = c.get(ROLES + "?keyword=讲师&status=DISABLED");
    assertThat(result.required("total").asInt()).isOne();
    assertThat(result.at("/items/0/id").asLong()).isEqualTo(id);
    c.delete(path);
    long next = c.newRole("讲师");
    assertThat(c.get(ROLES + "/" + next).required("name").asText()).isEqualTo("讲师");
  }

  @Test
  @DisplayName("BE-R6-02、BE-R6-04 禁止自继承、循环继承、删除仍被继承的角色")
  default void roleCycle() throws Exception {
    var c = client();
    long parent = c.newRole("父");
    long child = c.create(ROLES, role("子", List.of(parent), List.of()));
    String path = ROLES + "/" + parent;
    for (long candidate : List.of(parent, child)) {
      c.reject("PUT", path, role("父", List.of(candidate), List.of()), 409);
      assertThat(c.get(path).required("parentRoleIds")).isEmpty();
    }
    c.reject("DELETE", path, null, 409);
    assertThat(c.get(ROLES + "/" + child).at("/parentRoleIds/0").asLong()).isEqualTo(parent);
  }

  @Test
  @DisplayName("BE-R5j-03、BE-R5j-04、BE-R5j-05、BE-R6-03 菱形继承按权限去重，保留有效来源路径")
  default void diamond() throws Exception {
    var c = client();
    String path = APPS + "/" + c.application("diamond") + "/permissions";
    long permission = c.create(path, permission("view", "BUTTON", null));
    long d = c.newRole("丁", permission);
    long b = c.create(ROLES, role("乙", List.of(d), List.of()));
    long branch = c.create(ROLES, role("丙", List.of(d), List.of()));
    long a = c.create(ROLES, role("甲", List.of(b, branch), List.of()));
    long id = c.create(USERS, registration("paths", 1));
    c.assign(id, a);
    String grants = USERS + "/" + id + "/authorization";
    var permissions = c.get(grants).required("permissions");
    assertThat(permissions).hasSize(1);
    assertThat(permissions.get(0).required("sources")).extracting(source -> source.required("rolePath").toString())
        .containsExactlyInAnyOrder("[" + a + "," + b + "," + d + "]", "[" + a + "," + branch + "," + d + "]");
    assertThat(c.get(ROLES + "/" + a + "/authorization").at("/permissions/0/sources")).hasSize(2);
    c.status(ROLES + "/" + b, "DISABLED");
    var remaining = c.get(grants).at("/permissions/0");
    assertThat(remaining.required("sources")).hasSize(1);
    assertThat(remaining.at("/sources/0/rolePath/1").asLong()).isEqualTo(branch);
    assertThat(remaining.required("effective").booleanValue()).isTrue();
    c.status(ROLES + "/" + b, "ACTIVE");
    c.status(path + "/" + permission, "DISABLED");
    var inactive = c.get(grants).at("/permissions/0");
    assertThat(inactive.required("effective").booleanValue()).isFalse();
    assertThat(inactive.required("sources")).hasSize(2);
  }

  @Test
  @DisplayName("BE-R5h-01、BE-R12-01 授权写入后旧会话立即看到新结果")
  default void cacheRefresh() throws Exception {
    var c = client();
    long id = c.create(USERS, registration("cached", 1));
    long role = c.newRole("可撤销", 1L, 2L);
    c.assign(id, role);
    String session = c.login("cached", CENTER);
    String route = "/auth/permissions/application:view";
    for (int i = 0; i < 2; i++) {
      assertThat(c.call(session, "GET", route, null, 200).required("allowed").booleanValue()).isTrue();
    }
    c.call(session, "GET", "/auth/me", null, 200);
    assertThat(c.cache.getNativeCache().values()).isNotEmpty().allSatisfy(value ->
        assertThat(value.toString()).doesNotContain("测试用户", "cached"));
    c.put(ROLES + "/" + role, role("可撤销", List.of(), List.of(1L)));
    assertThat(c.call(session, "GET", route, null, 200).required("allowed").booleanValue()).isFalse();
  }

  @Test
  @DisplayName("BE-R5h-04、BE-R5j-02、BE-R5j-06 直接授权与继承并存，失去一条来源时其他来源仍有效")
  default void multipleSources() throws Exception {
    var c = client();
    long parent = c.newRole("被继承", 1L);
    long child = c.create(ROLES, role("继承者", List.of(parent), List.of()));
    long id = c.create(USERS, registration("reader", 1));
    String path = USERS + "/" + id + "/authorization";
    c.assign(id, parent, child);
    var both = c.get(path);
    var direct = both.required("roles").valueStream()
        .filter(item -> item.required("roleId").asLong() == parent).findFirst().orElseThrow();
    for (String flag : List.of("direct", "inherited", "effective", "inheritedEffective")) {
      assertThat(direct.required(flag).booleanValue()).isTrue();
    }
    assertThat(both.required("permissions")).hasSize(1);
    assertThat(both.at("/permissions/0/sources")).extracting(source -> source.required("rolePath").toString())
        .containsExactlyInAnyOrder("[" + parent + "]", "[" + child + "," + parent + "]");
    c.assign(id, child);
    var inherited = c.get(path);
    assertThat(inherited.at("/permissions/0/effective").booleanValue()).isTrue();
    assertThat(inherited.at("/permissions/0/sources")).hasSize(1);
    assertThat(c.get(USERS + "/" + id).required("roleIds")).extracting(item -> item.asLong()).containsExactly(child);
    c.assign(id, parent, child);
    c.status(ROLES + "/" + child, "DISABLED");
    var after = c.get(path).required("roles").valueStream()
        .filter(item -> item.required("roleId").asLong() == parent).findFirst().orElseThrow();
    assertThat(after.required("inherited").booleanValue()).isTrue();
    assertThat(after.required("direct").booleanValue()).isTrue();
    assertThat(after.required("effective").booleanValue()).isTrue();
    assertThat(after.required("inheritedEffective").booleanValue()).isFalse();
  }

  @Test
  @DisplayName("BE-R5j-08、BE-R5k-02、BE-R5k-03、BE-R5k-04、BE-R5k-06 本人只看到有效来源，撤去最后一个来源后权限消失")
  default void permissionSources() throws Exception {
    var c = client();
    long app = c.application("self");
    String path = APPS + "/" + app;
    long menu = c.create(path + "/permissions", permission("menu", "MENU", null));
    long button = c.create(path + "/permissions", permission("action", "BUTTON", menu));
    for (String op : List.of("edit", "save")) {
      c.create(path + "/apis", Map.of("operationId", op, "path", "/" + op,
          "httpMethod", "POST", "permissionIds", List.of(button)));
    }
    long base = c.newRole("基础", menu, button);
    long via = c.create(ROLES, role("间接", List.of(base), List.of()));
    long inactive = c.newRole("无效路径", menu, button);
    c.status(ROLES + "/" + inactive, "DISABLED");
    long login = c.newRole("自查", 1L, VIEW_OWN);
    long id = c.create(USERS, registration("self", 1));
    c.assign(id, login, base, via, inactive);
    String session = c.login("self", CENTER);
    String own = API + "me/permissions?applicationId=" + app;
    var grants = c.call(session, "GET", own, null, 200);
    assertThat(grants.required("permissions")).hasSize(2);
    var action = grants.required("permissions").valueStream()
        .filter(p -> p.required("code").asText().equals("action")).findFirst().orElseThrow();
    assertThat(action.required("sources")).extracting(s -> s.required("roleId").asLong()).doesNotContain(inactive);
    assertThat(action.required("sources")).extracting(source -> source.required("rolePath").toString())
        .containsExactlyInAnyOrder("[" + base + "]", "[" + via + "," + base + "]");
    var managed = c.get(USERS + "/" + id + "/authorization?applicationId=" + app);
    var detail = managed.required("permissions").valueStream()
        .filter(p -> p.required("code").asText().equals("action")).findFirst().orElseThrow();
    assertThat(detail.required("apis")).isEqualTo(action.required("apis"));
    assertThat(action.required("apis")).extracting(a ->
        a.required("httpMethod").asText() + " " + a.required("path").asText() + " " + a.required("operationId").asText())
        .containsExactlyInAnyOrder("POST /edit edit", "POST /save save");
    assertThat(c.get(own).required("permissions")).isEmpty();
    var admin = c.get(API + "me/permissions");
    assertThat(admin.required("roles")).extracting(r -> r.required("roleId").asLong()).containsExactly(1L);
    assertThat(admin.required("permissions")).extracting(p -> p.required("applicationId").asLong())
        .containsOnly(1L);
    c.assign(id, login, base);
    for (String target : List.of(path + "/permissions/" + menu, path + "/permissions/" + button,
        ROLES + "/" + base)) {
      c.status(target, "DISABLED");
      var current = c.call(session, "GET", own, null, 200);
      assertThat(current.required("permissions")).extracting(p -> p.required("code").asText()).doesNotContain("action");
      if (target.startsWith(ROLES)) {
        assertThat(current.required("roles")).extracting(r -> r.required("roleId").asLong()).doesNotContain(base);
      }
      c.status(target, "ACTIVE");
    }
    c.assign(id, login);
    assertThat(c.call(session, "GET", own, null, 200).required("permissions")).isEmpty();
  }

  @Test
  @DisplayName("BE-R6-05 角色名最多 24 个字符，描述允许空串且最多 48 个字符")
  default void roleFieldBounds() throws Exception {
    var c = client();
    long id = c.newRole("甲");
    String path = ROLES + "/" + id;
    assertThat(c.get(path).required("description").asText()).isEmpty();
    var values = new HashMap<>(role("甲", List.of(), List.of()));
    for (int length : List.of(1, 23, 24)) {
      String name = "角".repeat(length);
      values.put("name", name);
      c.put(path, values);
      assertThat(c.get(path).required("name").asText()).isEqualTo(name);
    }
    for (int length : List.of(1, 47, 48)) {
      String description = "述".repeat(length);
      values.put("description", description);
      c.put(path, values);
      assertThat(c.get(path).required("description").asText()).isEqualTo(description);
    }
    var saved = c.get(path);
    var total = c.get(ROLES).required("total");
    var tooLong = new HashMap<>(role("有效名称", List.of(), List.of()));
    tooLong.put("description", "述".repeat(49));
    for (var input : List.of(role("", List.of(), List.of()), role(" ".repeat(24), List.of(), List.of()),
        role("角".repeat(25), List.of(), List.of()), tooLong)) {
      c.reject("POST", ROLES, input, 400);
      c.reject("PUT", path, input, 400);
      assertThat(c.get(ROLES).required("total")).isEqualTo(total);
      assertThat(c.get(path)).isEqualTo(saved);
    }
  }
}
