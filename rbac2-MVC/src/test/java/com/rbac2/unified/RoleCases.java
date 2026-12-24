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

  /** 子角色的关键字只出现在描述中，和名称命中的停用角色组成两条筛选数据。 */
  @Test
  @DisplayName("BE-R6-06 按角色描述与状态筛选，基本资料只返回直接配置，授权详情另含继承权限")
  default void roleDescriptionAndGrants() throws Exception {
    MvcContract c = client();
    long parent = c.newRole("上级", 1L);
    long inactive = c.newRole("Reviewer");
    c.status(ROLES + "/" + inactive, "DISABLED");
    Map<String, Object> data = new HashMap<>(role("评阅员", List.of(parent), List.of(VIEW_OWN)));
    data.put("description", "Course Reviewer");
    long child = c.create(ROLES, data);
    String path = ROLES + "/" + child;
    String query = ROLES + "?keyword=rEViEw";
    assertThat(c.get(query).required("items")).extracting(item -> item.required("id").asLong())
        .containsExactly(inactive, child);
    assertThat(c.get(query + "&status=ACTIVE&pageSize=1").required("items")).containsExactly(c.get(path));
    assertThat(c.get(path).required("parentRoleIds")).extracting(id -> id.asLong()).containsExactly(parent);
    assertThat(c.get(path).required("permissionIds")).extracting(id -> id.asLong()).containsExactly(VIEW_OWN);
    assertThat(c.get(path + "/authorization").required("permissions"))
        .extracting(item -> item.required("permissionId").asLong()).containsExactlyInAnyOrder(1L, VIEW_OWN);
    for (int length : List.of(1, 127, 128)) {
      assertThat(c.get(ROLES + "?keyword=" + "z".repeat(length)).required("total").asInt()).isZero();
    }
    for (String invalid : List.of("", "z".repeat(129))) {
      c.reject("GET", ROLES + "?keyword=" + invalid, null, 400);
    }
  }

  /** 逐个改变一个必填字段，尤其区分遗漏列表与显式提交空列表。 */
  @Test
  @DisplayName("BE-R6-07 新增和编辑时拒绝缺失字段、空项、重复和非正编号，显式空列表可清空关系")
  default void requiredRoleConfiguration() throws Exception {
    MvcContract c = client();
    long parent = c.newRole("父角色");
    long child = c.create(ROLES, role("子角色", List.of(parent), List.of(VIEW_OWN)));
    String path = ROLES + "/" + child;
    com.fasterxml.jackson.databind.JsonNode before = c.get(path);
    Map<String, Object> valid = role("新名称", List.of(parent), List.of(VIEW_OWN));
    for (String field : valid.keySet()) {
      Map<String, Object> input = new HashMap<>(valid);
      input.remove(field);
      c.reject("POST", ROLES, input, 400);
      c.reject("PUT", path, input, 400);
      input.put(field, null);
      c.reject("POST", ROLES, input, 400);
      c.reject("PUT", path, input, 400);
    }
    for (String field : List.of("parentRoleIds", "permissionIds")) {
      long id = field.equals("parentRoleIds") ? parent : VIEW_OWN;
      Map<String, Object> input = new HashMap<>(valid);
      for (List<Long> ids : List.of(List.of(id, id), List.of(0L), List.of(-1L), java.util.Arrays.asList(id, null))) {
        input.put(field, ids);
        c.reject("POST", ROLES, input, 400);
        c.reject("PUT", path, input, 400);
      }
    }
    assertThat(c.get(ROLES + "?keyword=新名称").required("total").asInt()).isZero();
    assertThat(c.get(path)).isEqualTo(before);
    c.put(path, role("子角色", List.of(), List.of()));
    assertThat(c.get(path).required("parentRoleIds")).isEmpty();
    assertThat(c.get(path).required("permissionIds")).isEmpty();
  }

  /** 先验证失败操作回滚，再将菜单改为由中间角色直接提供，解除祖先的菜单授权。 */
  @Test
  @DisplayName("BE-R6-08 停用孙角色仍依赖菜单，撤去祖先唯一菜单时回滚，补授后可撤销")
  default void menuRemovalAcrossGenerations() throws Exception {
    MvcContract c = client();
    String catalog = APPS + "/" + c.application("courses") + "/permissions";
    long menu = c.create(catalog, permission("course:view", "MENU", null));
    long button = c.create(catalog, permission("course:edit", "BUTTON", menu));
    long root = c.newRole("祖先", menu);
    long middle = c.create(ROLES, role("中间", List.of(root), List.of()));
    long leaf = c.create(ROLES, role("孙角色", List.of(middle), List.of(button)));
    String path = ROLES + "/" + root;
    c.status(ROLES + "/" + leaf, "DISABLED");
    com.fasterxml.jackson.databind.JsonNode saved = c.get(path);
    Map<String, Object> clear = role("撤销菜单", List.of(), List.of());
    assertThat(c.reject("PUT", path, clear, 409).required("code").asText()).isEqualTo("CONFLICT");
    assertThat(c.get(path)).isEqualTo(saved);
    c.put(ROLES + "/" + middle, role("中间", List.of(root), List.of(menu)));
    c.put(path, clear);
    assertThat(c.get(path).required("permissionIds")).isEmpty();
    assertThat(c.get(ROLES + "/" + leaf).required("status").asText()).isEqualTo("DISABLED");
    c.status(ROLES + "/" + leaf, "ACTIVE");
    assertThat(c.get(ROLES + "/" + leaf + "/authorization").required("permissions"))
        .extracting(p -> p.required("permissionId").asLong()).containsExactlyInAnyOrder(menu, button);
  }

  /** 停用前置角色会让同一用户失去依赖条件，校验失败后状态和分配均应保留。 */
  @Test
  @DisplayName("BE-R6-09 停用前置角色导致用户违反角色共现，解除依赖角色后才可停用")
  default void disableRequiredRole() throws Exception {
    MvcContract c = client();
    long required = c.newRole("前置");
    long dependent = c.newRole("依赖");
    long id = c.create(USERS, registration("member", 1));
    c.assign(id, required, dependent);
    long rule = c.create(RULES, Map.of("name", "角色共现", "kind", "COOCCURRENCE", "targetType", "UR",
        "dependentId", dependent, "requiredIds", List.of(required)));
    String path = ROLES + "/" + required;
    com.fasterxml.jackson.databind.JsonNode failure =
        c.reject("PATCH", path + "/status", Map.of("status", "DISABLED"), 409);
    assertThat(failure.required("code").asText()).isEqualTo("CONSTRAINT_VIOLATION");
    assertThat(failure.required("violations")).extracting(v -> v.required("ruleId").asLong()).containsExactly(rule);
    assertThat(c.get(path).required("status").asText()).isEqualTo("ACTIVE");
    assertThat(c.get(USERS + "/" + id).required("roleIds")).extracting(item -> item.asLong())
        .containsExactlyInAnyOrder(required, dependent);
    c.assign(id, required);
    c.status(path, "DISABLED");
    assertThat(c.get(USERS + "/" + id).required("roleIds")).extracting(item -> item.asLong())
        .containsExactly(required);
  }

  /** 父角色停用时继承权限不生效，恢复时子角色将同时取得一对互斥权限。 */
  @Test
  @DisplayName("BE-R6-10 恢复父角色与子角色直接权限互斥时拒绝，解除冲突后恢复继承")
  default void enableConflictingParent() throws Exception {
    MvcContract c = client();
    String catalog = APPS + "/" + c.application("grading") + "/permissions";
    long first = c.create(catalog, permission("grade", "BUTTON", null));
    long second = c.create(catalog, permission("check", "BUTTON", null));
    long parent = c.newRole("评分", first);
    String path = ROLES + "/" + parent;
    c.status(path, "DISABLED");
    long child = c.create(ROLES, role("复核", List.of(parent), List.of(second)));
    String childPath = ROLES + "/" + child;
    long rule = c.create(RULES, Map.of("name", "评分复核互斥", "kind", "MUTEX", "targetType", "RP",
        "memberIds", List.of(first, second)));
    com.fasterxml.jackson.databind.JsonNode before = c.get(childPath);
    com.fasterxml.jackson.databind.JsonNode failure =
        c.reject("PATCH", path + "/status", Map.of("status", "ACTIVE"), 409);
    assertThat(failure.required("code").asText()).isEqualTo("CONSTRAINT_VIOLATION");
    assertThat(failure.required("violations")).extracting(v -> v.required("ruleId").asLong()).containsExactly(rule);
    assertThat(c.get(path).required("status").asText()).isEqualTo("DISABLED");
    assertThat(c.get(childPath)).isEqualTo(before);
    c.put(childPath, role("复核", List.of(parent), List.of()));
    c.status(path, "ACTIVE");
    assertThat(c.get(childPath + "/authorization").required("permissions")).singleElement().satisfies(grant -> {
      assertThat(grant.required("permissionId").asLong()).isEqualTo(first);
      assertThat(grant.required("effective").booleanValue()).isTrue();
    });
  }

  /** 逐次只保留一种删除阻塞条件，最后检查授权关系与权限本身的生命周期。 */
  @Test
  @DisplayName("BE-R6-11 停用账号和停用规则仍阻止角色删除，仅剩直接权限时可删除角色并保留权限")
  default void inactiveReferencesBlockDeletion() throws Exception {
    MvcContract c = client();
    long role = c.newRole("查阅", VIEW_OWN);
    String path = ROLES + "/" + role;
    long user = c.create(USERS, registration("reader", 1));
    c.assign(user, role);
    c.status(USERS + "/" + user, "DISABLED");
    assertThat(c.reject("DELETE", path, null, 409).required("code").asText()).isEqualTo("CONFLICT");
    assertThat(c.get(USERS + "/" + user).at("/roleIds/0").asLong()).isEqualTo(role);
    c.assign(user);
    long rule = c.create(RULES, Map.of("name", "读者名额", "targetType", "UR",
        "kind", "CARDINALITY", "memberId", role, "maxCount", 1));
    c.status(RULES + "/" + rule, "DISABLED");
    assertThat(c.reject("DELETE", path, null, 409).required("code").asText()).isEqualTo("CONFLICT");
    assertThat(c.get(path).at("/permissionIds/0").asLong()).isEqualTo(VIEW_OWN);
    c.delete(RULES + "/" + rule);
    c.delete(path);
    assertThat(c.get(APPS + "/1/permissions/" + VIEW_OWN).required("code").asText())
        .isEqualTo("permission:viewOwn");
  }

  /** 区分非法请求和编号格式合法但资源不存在，复查被拒绝的更新没有改变角色。 */
  @Test
  @DisplayName("BE-R6-12 不存在的角色、父角色或权限返回 404，状态或筛选参数非法返回 400")
  default void roleMissingReferences() throws Exception {
    MvcContract c = client();
    String path = ROLES + "/" + c.newRole("待检查", VIEW_OWN);
    com.fasterxml.jackson.databind.JsonNode before = c.get(path);
    for (Map<String, Object> input : List.of(role("新名称", List.of(99999L), List.of()),
        role("新名称", List.of(), List.of(99999L)))) {
      c.reject("POST", ROLES, input, 404);
      c.reject("PUT", path, input, 404);
      assertThat(c.get(path)).isEqualTo(before);
    }
    assertThat(c.get(ROLES + "?keyword=新名称").required("total").asInt()).isZero();
    c.reject("PUT", ROLES + "/99999", role("有效", List.of(), List.of()), 404);
    c.reject("PATCH", ROLES + "/99999/status", Map.of("status", "DISABLED"), 404);
    c.reject("GET", ROLES + "/99999/authorization", null, 404);
    c.reject("GET", path + "/authorization?applicationId=0", null, 400);
    c.reject("GET", ROLES + "?status=UNKNOWN", null, 400);
    c.reject("PATCH", path + "/status", Map.of("status", "active"), 400);
    assertThat(c.get(path)).isEqualTo(before);
  }
}
