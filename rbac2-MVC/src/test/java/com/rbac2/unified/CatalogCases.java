package com.rbac2.unified;

import static com.rbac2.unified.MvcContract.*;
import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

interface CatalogCases extends ContractFixture {
  private static Map<String, Object> api(String operation, String path, Long... permissions) {
    return Map.of("operationId", operation, "path", path, "httpMethod", "GET",
        "permissionIds", List.of(permissions));
  }

  @Test
  @DisplayName("BE-R8-01 孤立按钮授权失败，停用菜单后按钮失效")
  default void menu() throws Exception {
    var c = client();
    String path = APPS + "/" + c.application("menus") + "/permissions";
    long menu = c.create(path, permission("view", "MENU", null));
    long child = c.create(path, permission("edit", "BUTTON", menu));
    c.reject("POST", ROLES, role("编辑", List.of(), List.of(child)), 409);
    long role = c.newRole("编辑", menu, child);
    String grants = ROLES + "/" + role + "/authorization";
    assertThat(c.get(grants).required("permissions")).hasSize(2).allSatisfy(grant ->
        assertThat(grant.required("effective").booleanValue()).isTrue());
    c.status(path + "/" + menu, "DISABLED");
    assertThat(c.get(grants).required("permissions")).hasSize(2).allSatisfy(grant ->
        assertThat(grant.required("effective").booleanValue()).isFalse());
    c.reject("DELETE", path + "/" + menu, null, 409);
  }

  @Test
  @DisplayName("BE-R7f-01、BE-R7f-02、BE-R7f-04、BE-R8-02 独立按钮新增、查询、修改和删除")
  default void permissionLifecycle() throws Exception {
    var c = client();
    String app = APPS + "/" + c.application("buttons");
    String path = app + "/permissions";
    var data = permission("read", "BUTTON", null);
    long id = c.create(path, data);
    String uri = path + "/" + id;
    var detail = c.get(uri);
    assertThat(c.get(path)).containsExactly(detail);
    assertThat(detail.required("parentId").isNull()).isTrue();
    c.reject("DELETE", app, null, 409);
    c.status(uri, "DISABLED");
    c.reject("DELETE", app, null, 409);
    assertThat(c.get(uri).required("status").asText()).isEqualTo("DISABLED");
    data.put("name", "查看课表");
    c.put(uri, data);
    assertThat(c.get(uri).required("name").asText()).isEqualTo("查看课表");
    long api = c.create(app + "/apis", api("read", "/items", id));
    var before = c.get(app);
    var blocked = c.reject("DELETE", app, null, 409);
    assertThat(blocked.required("detail").asText()).contains("权限");
    assertThat(c.get(app)).isEqualTo(before);
    String endpoint = app + "/apis/" + api;
    assertThat(c.get(endpoint).at("/permissionIds/0").asLong()).isEqualTo(id);
    assertThat(c.get(uri).at("/apiIds/0").asLong()).isEqualTo(api);
    c.put(endpoint, api("read", "/items"));
    c.delete(endpoint);
    c.delete(uri);
    c.delete(app);
  }

  @Test
  @DisplayName("BE-R7f-03、BE-R7f-05、BE-R9-01、BE-R9-03 接口标识长度及两个唯一键")
  default void apiLifecycle() throws Exception {
    var c = client();
    String app = APPS + "/" + c.application("routes");
    String path = app + "/apis";
    String max = "x".repeat(128);
    long id = c.create(path, api(max, "/items"));
    String uri = path + "/" + id;
    assertThat(c.get(uri).required("operationId").asText()).isEqualTo(max);
    for (String operation : List.of("a", "a.b", "a:b", max.substring(1), max)) {
      c.put(uri, api(operation, "/items"));
      assertThat(c.get(uri).required("operationId").asText()).isEqualTo(operation);
    }
    var saved = c.get(uri);
    c.reject("POST", path, api(max, "/other"), 409);
    c.reject("POST", path, api("other", "/items"), 409);
    for (String operation : List.of("", " ".repeat(128), ".", "..", "bad!", max + "y")) {
      var invalid = api(operation, "/other");
      c.reject("POST", path, invalid, 400);
      c.reject("PUT", uri, invalid, 400);
      assertThat(c.get(uri)).isEqualTo(saved);
    }
    assertThat(c.get(path).required("total").asInt()).isOne();
    var blocked = c.reject("DELETE", app, null, 409);
    assertThat(blocked.required("detail").asText()).contains("接口");
    assertThat(c.get(path + "/" + id).required("operationId").asText()).isEqualTo(max);
    c.delete(path + "/" + id);
    c.delete(app);
  }

  @Test
  @DisplayName("BE-R7f-04、BE-R9-02 任一关联权限放行，解绑后立即失效")
  default void apiBinding() throws Exception {
    var c = client();
    String app = APPS + "/" + c.application("catalog");
    String permissions = app + "/permissions";
    long login = c.create(permissions, permission("application:login", "BUTTON", null));
    long other = c.create(permissions, permission("other", "BUTTON", null));
    long api = c.create(app + "/apis", api("listItems", "/items", other, login));
    long user = c.create(USERS, registration("caller", 1));
    c.assign(user, c.newRole("调用者", login));
    String bearer = c.login("caller", "catalog");
    String route = "/auth/api-permissions/listItems";
    assertThat(c.call(bearer, "GET", route, null, 200).required("allowed").booleanValue()).isTrue();
    String uri = app + "/apis/" + api;
    c.reject("DELETE", uri, null, 409);
    var original = c.get(app);
    var originalPermission = c.get(permissions + "/" + other);
    var blocked = c.reject("DELETE", app, null, 409);
    assertThat(blocked.required("detail").asText()).isNotBlank();
    assertThat(c.get(app)).isEqualTo(original);
    assertThat(c.get(permissions + "/" + other)).isEqualTo(originalPermission);
    c.reject("DELETE", permissions + "/" + other, null, 409);
    assertThat(c.get(uri).required("permissionIds")).extracting(item -> item.asLong())
        .containsExactlyInAnyOrder(login, other);
    c.put(uri, api("listItems", "/items"));
    assertThat(c.call(bearer, "GET", route, null, 200).required("allowed").booleanValue()).isFalse();
    c.delete(uri);
  }

  @Test
  @DisplayName("BE-R8-03 有下属按钮的菜单不能改为按钮，改挂到未授权菜单时回滚")
  default void menuChange() throws Exception {
    var c = client();
    String path = APPS + "/" + c.application("catalog") + "/permissions";
    long first = c.create(path, permission("first", "MENU", null));
    long second = c.create(path, permission("second", "MENU", null));
    long edit = c.create(path, permission("edit", "BUTTON", first));
    c.newRole("编辑者", first, edit);
    c.reject("PUT", path + "/" + first, permission("first", "BUTTON", null), 409);
    c.reject("PUT", path + "/" + edit, permission("edit", "BUTTON", second), 409);
    assertThat(c.get(path + "/" + first).required("type").asText()).isEqualTo("MENU");
    assertThat(c.get(path + "/" + edit).required("parentId").asLong()).isEqualTo(first);
    c.put(path + "/" + edit, permission("edit", "BUTTON", null));
    assertThat(c.get(path + "/" + edit).required("parentId").isNull()).isTrue();
  }

  @Test
  @DisplayName("BE-R8-04 权限登记和编辑保留完整标识，拒绝空值和超长标识")
  default void permissionCodeBounds() throws Exception {
    var c = client();
    String permissions = APPS + "/" + c.application("permission-codes") + "/permissions";
    String max = "a".repeat(96);
    long id = c.create(permissions, permission(max, "BUTTON", null));
    String uri = permissions + "/" + id;
    assertThat(c.get(uri).required("code").asText()).isEqualTo(max);
    for (int length : List.of(1, 95, 96)) {
      String code = "x".repeat(length);
      c.put(uri, permission(code, "BUTTON", null));
      assertThat(c.get(uri).required("code").asText()).isEqualTo(code);
    }
    var original = c.get(uri);
    for (String code : List.of("", " ".repeat(96), ".", "..", "a/b", max + "b")) {
      var input = permission(code, "BUTTON", null);
      assertThat(c.reject("POST", permissions, input, 400).required("code").asText()).isEqualTo("INVALID_INPUT");
      assertThat(c.reject("PUT", uri, input, 400).required("code").asText()).isEqualTo("INVALID_INPUT");
      assertThat(c.get(permissions)).containsExactly(original);
    }
  }

  @Test
  @DisplayName("BE-R9-04 接口路径按包含开头斜杠的总长度校验，最多 512 个字符")
  default void apiPathBounds() throws Exception {
    var c = client();
    String apis = APPS + "/" + c.application("path-bounds") + "/apis";
    String max = "/" + "x".repeat(511);
    long id = c.create(apis, api("read", max));
    String uri = apis + "/" + id;
    assertThat(c.get(uri).required("path").asText()).isEqualTo(max);
    for (String path : List.of("/", "/courses/{courseId}", max.substring(0, 511), max)) {
      c.put(uri, api("read", path));
      assertThat(c.get(uri).required("path").asText()).isEqualTo(path);
    }
    var original = c.get(uri);
    for (String path : List.of("", " ".repeat(512), max + "x", "items", "/a b", "/items?a=1", "/items#top")) {
      var input = api("other", path);
      assertThat(c.reject("POST", apis, input, 400).required("code").asText()).isEqualTo("INVALID_INPUT");
      assertThat(c.reject("PUT", uri, input, 400).required("code").asText()).isEqualTo("INVALID_INPUT");
      assertThat(c.get(apis).required("total").asInt()).isOne();
      assertThat(c.get(uri)).isEqualTo(original);
    }
  }

  @Test
  @DisplayName("BE-R9-05 同一接口的有效授权从两项减到零，清单和单项检查保持一致")
  default void lastApiGrant() throws Exception {
    var c = client();
    String app = APPS + "/" + c.application("items") + "/";
    long login = c.create(app + "permissions", permission("application:login", "BUTTON", null));
    long first = c.create(app + "permissions", permission("first", "BUTTON", null));
    long second = c.create(app + "permissions", permission("second", "BUTTON", null));
    c.create(app + "apis", api("listItems", "/items", first, second));
    long user = c.create(USERS, registration("reader", 1));
    long access = c.newRole("登录", login);
    long a = c.newRole("第一来源", first);
    long b = c.newRole("第二来源", second);
    c.assign(user, access, a, b);
    String token = c.login("reader", "items");
    assertItemAccess(c, token, true);
    c.assign(user, access, b);
    assertItemAccess(c, token, true);
    c.assign(user, access);
    assertItemAccess(c, token, false);
    c.assign(user, access, a);
    assertItemAccess(c, token, true);
  }

  private static void assertItemAccess(MvcContract c, String token, boolean allowed) throws Exception {
    String path = "/auth/api-permissions";
    var list = c.call(token, "GET", path, null, 200).required("operationIds");
    assertThat(list).extracting(item -> item.asText())
        .containsExactlyElementsOf(allowed ? List.of("listItems") : List.of());
    var decision = c.call(token, "GET", path + "/listItems", null, 200);
    assertThat(decision.required("allowed")).isEqualTo(c.json.getNodeFactory().booleanNode(allowed));
  }

  @Test
  @DisplayName("BE-R8-05 菜单和独立按钮须显式提交空上级，省略字段不等于解除关联")
  default void permissionParent() throws Exception {
    var c = client();
    String catalog = APPS + "/" + c.application("parents") + "/permissions";
    for (String type : List.of("MENU", "BUTTON")) {
      var input = permission(type, type, null);
      input.remove("parentId");
      var before = c.get(catalog);
      c.reject("POST", catalog, input, 400);
      assertThat(c.get(catalog)).isEqualTo(before);
      input.put("parentId", null);
      String path = catalog + "/" + c.create(catalog, input);
      var saved = c.get(path);
      assertThat(saved.required("parentId").isNull()).isTrue();
      input.remove("parentId");
      input.put("name", "不应保存");
      c.reject("PUT", path, input, 400);
      assertThat(c.get(path)).isEqualTo(saved);
    }
  }
}
