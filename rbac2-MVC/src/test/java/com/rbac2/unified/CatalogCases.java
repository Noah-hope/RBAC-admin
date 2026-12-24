package com.rbac2.unified;

import static com.rbac2.unified.MvcContract.*;
import static org.assertj.core.api.Assertions.assertThat;

import com.fasterxml.jackson.databind.JsonNode;
import java.util.Arrays;
import java.util.HashMap;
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
    for (String operation : List.of("", " ".repeat(128), ".", "..", "bad!", "a/b", "a b", max + "y")) {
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
    JsonNode removed = c.call(bearer, "GET", route, null, 200);
    assertThat(removed.required("operationId").asText()).isEqualTo("listItems");
    assertThat(removed.required("allowed").booleanValue()).isFalse();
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
    for (String code : List.of("", " ".repeat(96), ".", "..", "a/b", "a b", max + "b")) {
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

  @Test
  @DisplayName("BE-R8-10 权限标识在应用内唯一，跨应用同名允许，不能借其他应用路径修改")
  default void permissionScope() throws Exception {
    MvcContract c = client();
    String local = APPS + "/" + c.application("local") + "/permissions";
    String remote = APPS + "/" + c.application("remote") + "/permissions";
    Map<String, Object> read = permission("course:read", "BUTTON", null);
    long first = c.create(local, read);
    long second = c.create(local, permission("course.write", "BUTTON", null));
    long foreign = c.create(remote, read);
    String uri = local + "/" + second;
    JsonNode saved = c.get(uri);
    c.status(local + "/" + first, "DISABLED");
    c.reject("POST", local, read, 409);
    c.reject("PUT", uri, read, 409);
    c.reject("PUT", remote + "/" + second, permission("moved", "BUTTON", null), 404);
    assertThat(c.get(uri)).isEqualTo(saved);
    assertThat(c.get(local)).hasSize(2);
    assertThat(c.get(remote)).containsExactly(c.get(remote + "/" + foreign));
  }

  @Test
  @DisplayName("BE-R8-11 菜单恢复不启用原已停用的按钮，原授权和接口关联保留")
  default void restoreMenuWithDisabledButton() throws Exception {
    MvcContract c = client();
    String base = APPS + "/" + c.application("restore-menu");
    String path = base + "/permissions";
    long menu = c.create(path, permission("entry", "MENU", null));
    long view = c.create(path, permission("view", "BUTTON", menu));
    long edit = c.create(path, permission("edit", "BUTTON", menu));
    long endpoint = c.create(base + "/apis", api("edit", "/items", edit));
    String role = ROLES + "/" + c.newRole("菜单恢复", menu, view, edit);
    JsonNode original = c.get(role);
    c.status(path + "/" + edit, "DISABLED");
    JsonNode before = c.get(role + "/authorization");
    c.status(path + "/" + menu, "DISABLED");
    assertThat(c.get(path + "/" + view).required("status").asText()).isEqualTo("ACTIVE");
    assertThat(c.get(role + "/authorization").required("permissions")).hasSize(3)
        .allSatisfy(p -> assertThat(p.required("effective").booleanValue()).isFalse());
    c.status(path + "/" + menu, "ACTIVE");
    assertThat(c.get(path + "/" + edit).required("status").asText()).isEqualTo("DISABLED");
    assertThat(c.get(role)).isEqualTo(original);
    assertThat(c.get(role + "/authorization")).isEqualTo(before);
    assertThat(c.get(path + "/" + edit).at("/apiIds/0").asLong()).isEqualTo(endpoint);
    assertThat(c.get(base + "/apis/" + endpoint).at("/permissionIds/0").asLong()).isEqualTo(edit);
  }

  @Test
  @DisplayName("BE-R8-12 停用角色、规则和下属按钮仍阻止删除权限，逐项解除后才可删除")
  default void disabledReferencesBlockDeletion() throws Exception {
    MvcContract c = client();
    String path = APPS + "/" + c.application("retained") + "/permissions";
    long menu = c.create(path, permission("users", "MENU", null));
    long assigned = c.create(path, permission("assigned", "BUTTON", null));
    long referenced = c.create(path, permission("referenced", "BUTTON", null));
    long button = c.create(path, permission("read", "BUTTON", menu));
    String role = ROLES + "/" + c.newRole("停用角色", assigned);
    String rule = RULES + "/" + c.create(RULES, Map.of("name", "停用规则", "kind", "CARDINALITY",
        "targetType", "RP", "memberId", referenced, "maxCount", 1));
    c.status(role, "DISABLED");
    c.status(rule, "DISABLED");
    c.status(path + "/" + button, "DISABLED");
    Map<Long, String> references = Map.of(assigned, role, referenced, rule, menu, path + "/" + button);
    for (Map.Entry<Long, String> entry : references.entrySet()) {
      String uri = path + "/" + entry.getKey();
      JsonNode original = c.get(uri);
      c.reject("DELETE", uri, null, 409);
      assertThat(c.get(uri)).isEqualTo(original);
      c.delete(entry.getValue());
      c.delete(uri);
    }
  }

  @Test
  @DisplayName("BE-R9-08 双向替换关联仅影响本对象，跨应用和不存在的引用整次回滚")
  default void replaceCatalogLinks() throws Exception {
    MvcContract c = client();
    String base = APPS + "/" + c.application("binding");
    String other = APPS + "/" + c.application("elsewhere");
    String permissions = base + "/permissions";
    String apis = base + "/apis";
    long a = c.create(permissions, permission("a", "BUTTON", null));
    long b = c.create(permissions, permission("b", "BUTTON", null));
    long foreign = c.create(other + "/permissions", permission("a", "BUTTON", null));
    long remote = c.create(other + "/apis", api("one", "/one", foreign));
    long first = c.create(apis, api("one", "/one", b));
    long second = c.create(apis, api("two", "/two"));
    String p = permissions + "/" + a;
    String endpoint = apis + "/" + first;
    c.put(p, permission("a", "BUTTON", null, first, second));
    assertThat(c.get(endpoint).required("permissionIds")).extracting(JsonNode::asLong)
        .containsExactlyInAnyOrder(a, b);
    JsonNode savedPermission = c.get(p);
    JsonNode savedApi = c.get(endpoint);
    for (int expected : List.of(404, 409)) {
      long invalidApi = expected == 404 ? Long.MAX_VALUE : remote;
      long invalidPermission = expected == 404 ? Long.MAX_VALUE : foreign;
      c.reject("PUT", p, permission("changed", "BUTTON", null, first, invalidApi), expected);
      c.reject("PUT", endpoint, api("changed", "/changed", b, invalidPermission), expected);
      assertThat(c.get(p)).isEqualTo(savedPermission);
      assertThat(c.get(endpoint)).isEqualTo(savedApi);
    }
    c.put(endpoint, api("one", "/one", b));
    assertThat(c.get(p).at("/apiIds/0").asLong()).isEqualTo(second);
    assertThat(c.get(p).required("apiIds")).hasSize(1);
    c.put(p, permission("a", "BUTTON", null));
    assertThat(c.get(apis + "/" + second).required("permissionIds")).isEmpty();
    assertThat(c.get(endpoint).at("/permissionIds/0").asLong()).isEqualTo(b);
  }

  @Test
  @DisplayName("BE-R9-09 接口和权限关联列表不得缺失、重复、含空项或非正编号")
  default void invalidLinkLists() throws Exception {
    MvcContract c = client();
    String base = APPS + "/" + c.application("link-input");
    long p = c.create(base + "/permissions", permission("read", "BUTTON", null));
    long a = c.create(base + "/apis", api("list", "/items", p));
    rejectInvalidLinks(c, base + "/permissions/" + p, permission("changed", "BUTTON", null), "apiIds", a);
    rejectInvalidLinks(c, base + "/apis/" + a, api("changed", "/other"), "permissionIds", p);
  }

  /** 省略字段不能清空关联。每次拒绝后都重新读取原对象。 */
  private static void rejectInvalidLinks(MvcContract c, String uri, Map<String, Object> body,
      String field, long id) throws Exception {
    JsonNode original = c.get(uri);
    Map<String, Object> input = new HashMap<>(body);
    input.remove(field);
    c.reject("PUT", uri, input, 400);
    assertThat(c.get(uri)).isEqualTo(original);
    for (List<Long> values : List.of(List.of(id, id), Arrays.asList(id, null), List.of(0L), List.of(-1L))) {
      input.put(field, values);
      c.reject("PUT", uri, input, 400);
      assertThat(c.get(uri)).isEqualTo(original);
    }
  }

  @Test
  @DisplayName("BE-R9-10 同路径可用七种不同方法，重复路由冲突，非法方法和漏填字段拒绝保存")
  default void apiMethods() throws Exception {
    MvcContract c = client();
    String apis = APPS + "/" + c.application("methods") + "/apis";
    for (String method : List.of("GET", "POST", "PUT", "PATCH", "DELETE", "HEAD", "OPTIONS")) {
      Map<String, Object> input = new HashMap<>(api("op." + method, "/items"));
      input.put("httpMethod", method);
      String uri = apis + "/" + c.create(apis, input);
      c.put(uri, input);
      assertThat(c.get(uri).required("httpMethod").asText()).isEqualTo(method);
    }
    long id = c.create(apis, api("query", "/query"));
    String uri = apis + "/" + id;
    JsonNode saved = c.get(uri);
    c.reject("PUT", uri, api("query", "/items"), 409);
    c.reject("PUT", uri, api("op.POST", "/query"), 409);
    for (String field : List.of("httpMethod", "operationId", "path")) {
      Map<String, Object> invalid = new HashMap<>(api("other", "/other"));
      invalid.remove(field);
      c.reject("PUT", uri, invalid, 400);
    }
    Map<String, Object> invalid = new HashMap<>(api("other", "/other"));
    invalid.put("httpMethod", "TRACE");
    c.reject("POST", apis, invalid, 400);
    c.reject("PUT", uri, invalid, 400);
    assertThat(c.get(uri)).isEqualTo(saved);
    assertThat(c.get(apis).required("total").asInt()).isEqualTo(8);
  }

  @Test
  @DisplayName("BE-R9-11 接口先按应用、方法、权限与关键字取交集，再按编号分页")
  default void filteredApiPages() throws Exception {
    MvcContract c = client();
    String base = APPS + "/" + c.application("search");
    String apis = base + "/apis";
    long p = c.create(base + "/permissions", permission("view", "BUTTON", null));
    long first = c.create(apis, api("courseList", "/all", p));
    c.create(apis, api("unbound", "/course"));
    long second = c.create(apis, api("details", "/Course/{id}", p));
    c.create(apis, Map.of("operationId", "createCourse", "httpMethod", "POST",
        "path", "/all", "permissionIds", List.of(p)));
    String query = apis + "?keyword=COURSE&httpMethod=GET&permissionId=" + p + "&pageSize=1";
    assertThat(c.get(query).at("/items/0/id").asLong()).isEqualTo(first);
    assertThat(c.get(query + "&page=2").at("/items/0/id").asLong()).isEqualTo(second);
    JsonNode empty = c.get(query + "&page=3");
    assertThat(empty.required("items")).isEmpty();
    assertThat(empty.required("total").asInt()).isEqualTo(2);
    assertThat(c.get(apis + "?keyword=course").required("total").asInt()).isEqualTo(4);
    for (String invalid : List.of("page=0", "pageSize=0", "pageSize=101", "permissionId=0",
        "httpMethod=TRACE", "keyword=", "keyword=" + "x".repeat(129))) {
      c.reject("GET", apis + "?" + invalid, null, 400);
    }
    assertThat(c.get(apis + "?keyword=" + "x".repeat(128) + "&pageSize=100").required("total").asInt()).isZero();
  }

  /** 新增和编辑使用相同的非法上级。每次拒绝后核对整个目录，防止改名或改挂部分生效。 */
  @Test
  @DisplayName("BE-R8-14 菜单不能嵌套，按钮不能指向自身或其他按钮，跨应用菜单不可见，登录权限须独立")
  default void invalidPermissionParents() throws Exception {
    MvcContract c = client();
    String local = APPS + "/" + c.application("campus") + "/permissions";
    String remote = APPS + "/" + c.application("branch") + "/permissions";
    long menu = c.create(local, permission("courses", "MENU", null));
    long button = c.create(local, permission("view", "BUTTON", menu));
    long other = c.create(local, permission("edit", "BUTTON", null));
    long foreign = c.create(remote, permission("remote", "MENU", null));
    String path = local + "/" + button;
    JsonNode before = c.get(local);
    for (Map<String, Object> input : List.of(permission("nested", "MENU", menu),
        permission("child", "BUTTON", other), permission("application:login", "MENU", null),
        permission("application:login", "BUTTON", menu))) {
      c.reject("POST", local, input, 409);
      c.reject("PUT", path, input, 409);
      assertThat(c.get(local)).isEqualTo(before);
    }
    c.reject("PUT", path, permission("self", "BUTTON", button), 409);
    Map<String, Object> outside = permission("outside", "BUTTON", foreign);
    c.reject("POST", local, outside, 404);
    c.reject("PUT", path, outside, 404);
    assertThat(c.get(local)).isEqualTo(before);
    c.put(path, permission("application:login", "BUTTON", null));
    assertThat(c.get(path).required("parentId").isNull()).isTrue();
    assertThat(c.get(path).required("code").asText()).isEqualTo("application:login");
  }

  /** 角色已获授两个菜单。改挂的唯一阻碍是新菜单停用后，导出权限失去前置的查询权限。 */
  @Test
  @DisplayName("BE-R8-15 改挂按钮触发权限共现冲突时保留原菜单和接口关联，停用规则后可改挂")
  default void reparentButtonWithPrerequisite() throws Exception {
    MvcContract c = client();
    String app = APPS + "/" + c.application("transcript");
    String permissions = app + "/permissions";
    long original = c.create(permissions, permission("current", "MENU", null));
    long next = c.create(permissions, permission("archive", "MENU", null));
    long read = c.create(permissions, permission("read", "BUTTON", original));
    long export = c.create(permissions, permission("export", "BUTTON", null));
    long endpoint = c.create(app + "/apis", api("readGrades", "/grades", read));
    c.newRole("报表员", original, next, read, export);
    c.status(permissions + "/" + next, "DISABLED");
    long rule = c.create(RULES, Map.of("name", "先查再导出", "kind", "COOCCURRENCE",
        "targetType", "RP", "dependentId", export, "requiredIds", List.of(read)));
    String path = permissions + "/" + read;
    String route = app + "/apis/" + endpoint;
    JsonNode saved = c.get(path);
    Map<String, Object> change = permission("read", "BUTTON", next);
    JsonNode error = c.reject("PUT", path, change, 409);
    assertThat(error.required("code").asText()).isEqualTo("CONSTRAINT_VIOLATION");
    assertThat(error.at("/violations/0/ruleId").asLong()).isEqualTo(rule);
    assertThat(c.get(path)).isEqualTo(saved);
    assertThat(c.get(route).at("/permissionIds/0").asLong()).isEqualTo(read);
    c.status(RULES + "/" + rule, "DISABLED");
    c.put(path, change);
    assertThat(c.get(path).required("parentId").asLong()).isEqualTo(next);
    assertThat(c.get(route).required("permissionIds")).isEmpty();
  }
}
