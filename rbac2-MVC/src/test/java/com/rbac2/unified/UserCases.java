package com.rbac2.unified;

import static com.rbac2.unified.MvcContract.*;
import static org.assertj.core.api.Assertions.assertThat;

import com.fasterxml.jackson.databind.JsonNode;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

interface UserCases extends ContractFixture {
  @Test
  @DisplayName("BE-R5-08、BE-R5-09、BE-R5-10、BE-R5-11、BE-R5-12、BE-R5c-04 新增用户时拒绝非法资料、缺失的初始密码及越权字段")
  default void userInput() throws Exception {
    var c = client();
    var fields = Map.of("username", List.of("", "a b", " ".repeat(32), "a".repeat(33)),
        "phone", List.of("", " ".repeat(24), "1".repeat(25)), "name", List.of("", " ".repeat(24), "名".repeat(25)),
        "departmentId", List.of(0, -1, "x"), "initialPassword", List.of(""));
    for (var entry : fields.entrySet()) {
      String key = entry.getKey();
      var data = registration("newuser", 1);
      data.remove(key);
      c.reject("POST", USERS, data, 400);
      data.put(key, null);
      c.reject("POST", USERS, data, 400);
      for (Object invalid : entry.getValue()) {
        data.put(key, invalid);
        c.reject("POST", USERS, data, 400);
      }
    }
    for (String extra : List.of("roleIds", "status")) {
      var data = registration("newuser", 1);
      data.put(extra, extra.equals("roleIds") ? List.of(1) : "DISABLED");
      c.reject("POST", USERS, data, 400);
    }
    assertThat(c.get(USERS).required("total").asInt()).isOne();
  }

  @Test
  @DisplayName("BE-R5b-03、BE-R5c-01、BE-R5c-02、BE-R5c-03、BE-R5c-05、BE-R5j-01 最短资料和最长资料可用，重复账号和不存在的部门不得写入")
  default void createUsers() throws Exception {
    var c = client();
    var minimal = Map.of("username", "a", "name", "甲", "phone", "1", "initialPassword", "a", "departmentId", 1);
    long id = c.create(USERS, minimal);
    var detail = c.get(USERS + "/" + id);
    assertThat(detail.required("roleIds")).isEmpty();
    assertThat(detail.required("status").asText()).isEqualTo("ACTIVE");
    var grants = c.get(USERS + "/" + id + "/authorization");
    assertThat(grants.required("permissions")).isEmpty();
    assertThat(grants.required("roles")).isEmpty();
    long child = c.department("一部", 1);
    c.reject("POST", USERS, registration("a", child), 409);
    c.status(USERS + "/" + id, "DISABLED");
    c.reject("POST", USERS, registration("a", child), 409);
    c.reject("POST", USERS, registration("missing", 9999), 404);
    var max = registration("n".repeat(32), child);
    max.put("name", "李".repeat(24));
    max.put("phone", "1".repeat(24));
    var saved = c.get(USERS + "/" + c.create(USERS, max));
    for (String field : List.of("username", "name", "phone")) {
      assertThat(saved.required(field).asText()).isEqualTo(max.get(field));
    }
    assertThat(saved.required("departmentId").asLong()).isEqualTo(child);
  }

  @Test
  @DisplayName("BE-R5a-02、BE-R5a-03、BE-R5a-04、BE-R5a-07、BE-R5a-12 部门直属、下级、角色与状态筛选")
  default void userFilters() throws Exception {
    var c = client();
    long parent = c.department("甲", 1);
    long child = c.department("乙", parent);
    long leaf = c.department("丙", child);
    long one = c.create(USERS, registration("one", parent));
    long two = c.create(USERS, registration("two", child));
    long three = c.create(USERS, registration("three", leaf));
    long role = c.newRole("读取");
    c.assign(two, role);
    c.status(USERS + "/" + two, "DISABLED");
    String path = USERS + "?departmentId=" + parent;
    var page = c.get(USERS);
    assertThat(page.required("page").asInt()).isOne();
    assertThat(page.required("pageSize").asInt()).isEqualTo(20);
    assertThat(page.required("total").asInt()).isEqualTo(4);
    assertThat(page.required("items")).extracting(item -> item.required("id").asLong())
        .containsExactlyInAnyOrder(1L, one, two, three);
    for (var entry : Map.of(one, parent, two, child, three, leaf, 1L, 1L).entrySet()) {
      var record = c.get(USERS + "/" + entry.getKey());
      assertThat(record.required("id").asLong()).isEqualTo(entry.getKey());
      assertThat(record.required("departmentId").asLong()).isEqualTo(entry.getValue());
      assertThat(record.required("username").asText()).isEqualTo(
          Map.of(1L, "admin", one, "one", two, "two", three, "three").get(entry.getKey()));
      assertThat(record.required("phone").asText()).isEqualTo(entry.getKey() == 1 ? "13800000000" : "13500000000");
      assertThat(record.required("name").asText()).isEqualTo(entry.getKey() == 1 ? "管理员" : "测试用户");
      assertThat(record.required("status").asText()).isEqualTo(entry.getKey() == two ? "DISABLED" : "ACTIVE");
    }
    var direct = c.get(path + "&includeChildren=false");
    assertThat(c.get(path)).isEqualTo(direct);
    assertThat(direct.required("total").asInt()).isOne();
    assertThat(direct.at("/items/0/id").asLong()).isEqualTo(one);
    var nested = c.get(path + "&includeChildren=true");
    assertThat(nested.required("total").asInt()).isEqualTo(3);
    assertThat(nested.required("items")).extracting(item -> item.required("id").asLong())
        .containsExactlyInAnyOrder(one, two, three);
    var filtered = c.get(path + "&includeChildren=true&keyword=two&status=DISABLED&roleId=" + role);
    assertThat(filtered.required("total").asInt()).isOne();
    assertThat(filtered.at("/items/0/id").asLong()).isEqualTo(two);
    for (String state : List.of("ACTIVE", "DISABLED")) {
      var byName = c.get(path + "&includeChildren=true&keyword=测试用户&status=" + state + "&roleId=" + role);
      assertThat(byName.required("total").asInt()).isEqualTo(state.equals("ACTIVE") ? 0 : 1);
    }
    var empty = c.get(path + "&roleId=" + role);
    assertThat(empty.required("total").asInt()).isZero();
    assertThat(empty.required("items")).isEmpty();
  }

  @Test
  @DisplayName("BE-R5d-03、BE-R5e-01、BE-R5e-04 资料修改与调动保留角色，失败不覆盖原资料")
  default void moveUser() throws Exception {
    var c = client();
    long unit = c.department("分部", 1);
    long id = c.create(USERS, registration("move", 1));
    long role = c.newRole("业务员", 1L);
    long extra = c.newRole("教员");
    c.assign(id, role, extra);
    String path = USERS + "/" + id;
    var data = user("move", 1);
    data.put("phone", "10086");
    assertThat(c.put(path, data).required("phone").asText()).isEqualTo("10086");
    c.put(path, user("moved", unit));
    var saved = c.get(path);
    assertThat(saved.required("username").asText()).isEqualTo("moved");
    assertThat(saved.required("departmentId").asLong()).isEqualTo(unit);
    assertThat(saved.required("roleIds")).extracting(item -> item.asLong()).containsExactlyInAnyOrder(role, extra);
    var conflict = user("admin", unit);
    conflict.put("phone", "10001");
    conflict.put("name", "重名");
    c.reject("PUT", path, conflict, 409);
    c.reject("PUT", path, user("oops", 99999), 404);
    assertThat(c.get(path)).isEqualTo(saved);
  }

  @Test
  @DisplayName("BE-R5b-02、BE-R5f-01、BE-R5f-02、BE-R5f-04 停用后保留角色并拒绝访问，恢复后可登录，非法状态返回 400")
  default void userStatus() throws Exception {
    var c = client();
    long id = c.create(USERS, registration("staff", 1));
    String path = USERS + "/" + id;
    long role = c.newRole("员工", 1L);
    c.assign(id, role);
    String previous = c.login("staff", CENTER);
    c.status(path, "DISABLED");
    c.call(previous, "GET", "/auth/me", null, 401);
    var user = c.get(path);
    assertThat(user.required("status").asText()).isEqualTo("DISABLED");
    assertThat(user.at("/roleIds/0").asLong()).isEqualTo(role);
    c.call(null, "POST", "/auth/login", Map.of("username", "staff", "password", PASSWORD,
        "systems", List.of(CENTER)), 403);
    c.status(path, "ACTIVE");
    c.login("staff", CENTER);
    c.reject("PATCH", path + "/status", Map.of("status", "UNKNOWN"), 400);
    c.reject("PATCH", path + "/status", Map.of("status", "active"), 400);
    c.reject("PATCH", path + "/status", Map.of(), 400);
    c.reject("PATCH", path + "/status", c.json.createObjectNode().putNull("status"), 400);
  }

  @Test
  @DisplayName("BE-R5g-01、BE-R5g-02、BE-R5g-03、BE-R5g-04 有角色时拒绝删除，解除最后一个角色后删除并注销会话")
  default void userDeletion() throws Exception {
    var c = client();
    long id = c.create(USERS, registration("departed", 1));
    String path = USERS + "/" + id;
    long role = c.newRole("读者", 1L);
    long extra = c.newRole("临时");
    long app = c.application("school");
    long login = c.create(APPS + "/" + app + "/permissions", permission("application:login", "BUTTON", null));
    c.put(ROLES + "/" + role, role("读者", List.of(), List.of(1L, login)));
    c.assign(id, role, extra);
    String first = c.login("departed", CENTER);
    String second = c.login("departed", "school");
    c.assign(id, role);
    c.reject("DELETE", path, null, 409);
    c.status(ROLES + "/" + role, "DISABLED");
    c.reject("DELETE", path, null, 409);
    assertThat(c.get(path).required("roleIds")).hasSize(1);
    c.assign(id);
    assertThat(c.get(path).required("roleIds")).isEmpty();
    c.delete(path);
    for (String session : List.of(first, second)) {
      c.call(session, "GET", "/auth/me", null, 401);
    }
    assertThat(c.db.queryForObject("select count(*) from sys_session where user_id=?", Integer.class, id)).isZero();
    assertThat(c.get("/auth/me").required("no").asText()).isEqualTo("admin");
  }

  @Test
  @DisplayName("BE-R5h-02、BE-R5h-03、BE-R5h-05、BE-R5h-06 直接角色全量替换，非法集合不改动已有授权")
  default void replaceRoles() throws Exception {
    var c = client();
    long id = c.create(USERS, registration("assigned", 1));
    long a = c.newRole("甲", 1L);
    long b = c.newRole("乙");
    long d = c.newRole("丙");
    String path = USERS + "/" + id;
    c.assign(id, a, b);
    assertThat(c.get(USERS + "/" + id + "/authorization").required("permissions")).hasSize(1);
    c.assign(id, b, d);
    assertThat(c.get(USERS + "/" + id + "/authorization").required("permissions")).isEmpty();
    c.reject("PUT", path + "/roles", Map.of(), 400);
    c.reject("PUT", path + "/roles", c.json.createObjectNode().putNull("roleIds"), 400);
    for (var ids : List.of(List.of(a, a), List.of(-1L), List.of(0L), Arrays.asList(a, null))) {
      c.reject("PUT", path + "/roles", Map.of("roleIds", ids), 400);
    }
    c.reject("PUT", path + "/roles", Map.of("roleIds", List.of(a, 9999)), 404);
    assertThat(c.get(path).required("roleIds")).extracting(value -> value.asLong()).containsExactlyInAnyOrder(b, d);
    c.assign(id, a, b);
    c.assign(id);
    assertThat(c.get(path).required("roleIds")).isEmpty();
    assertThat(c.get(path + "/authorization").required("permissions")).isEmpty();
  }

  @Test
  @DisplayName("BE-R5i-01、BE-R5i-02、BE-R5i-03、BE-R5i-04 批量增授与撤销只报告实际变化的用户，重复提交无副作用")
  default void batchDelta() throws Exception {
    var c = client();
    long a = c.create(USERS, registration("one", 1));
    long b = c.create(USERS, registration("two", 1));
    long r = c.newRole("原角色");
    long add = c.newRole("新增");
    long extra = c.newRole("新增二");
    c.assign(a, r, add);
    c.assign(b, r);
    String path = API + "user-role-assignments";
    var grant = Map.of("userIds", List.of(a, b), "roleIds", List.of(add), "action", "GRANT");
    var changed = c.call(c.token, "POST", path, grant, 200).required("changedUserIds");
    assertThat(changed).hasSize(1);
    assertThat(changed.get(0).asLong()).isEqualTo(b);
    assertThat(c.call(c.token, "POST", path, grant, 200).required("changedUserIds")).isEmpty();
    c.assign(a, r);
    c.assign(b, r);
    for (String action : List.of("GRANT", "REVOKE")) {
      var body = Map.of("userIds", List.of(a, b), "roleIds", List.of(add, extra), "action", action);
      var result = c.call(c.token, "POST", path, body, 200);
      assertThat(result.required("changedUserIds")).extracting(value -> value.asLong()).containsExactlyInAnyOrder(a, b);
      for (long id : List.of(a, b)) {
        var ids = c.get(USERS + "/" + id).required("roleIds");
        assertThat(ids).extracting(value -> value.asLong()).containsExactlyInAnyOrderElementsOf(
            action.equals("GRANT") ? List.of(r, add, extra) : List.of(r));
      }
    }
  }

  @Test
  @DisplayName("BE-R5a-08、BE-R5a-09、BE-R5a-11 一百零一条记录的分页与关键字筛选")
  default void pageBounds() throws Exception {
    var c = client();
    var template = c.users.findById(1L).orElseThrow();
    for (long id = 2; id <= 101; id++) {
      var user = new com.rbac2.unified.infrastructure.persistence.entity.UserEntity();
      user.setId(id);
      user.setDepartmentId(1L);
      user.setUsername("member" + id);
      user.setStatus(template.getStatus());
      user.setPasswordHash(template.getPasswordHash());
      user.setPhoneCiphertext(template.getPhoneCiphertext());
      user.setNameCiphertext(template.getNameCiphertext());
      c.db.update("insert into sys_user (id,department_id,username,password_hash,name_ciphertext,"
          + "phone_ciphertext,status,profile_mac,role_set_mac) values (?,1,?,?,?,?,'ACTIVE',?,?)",
          id, user.getUsername(), user.getPasswordHash(), user.getNameCiphertext(), user.getPhoneCiphertext(),
          c.protection.profile(user), c.protection.roles(id, List.of()));
    }
    for (String query : List.of("pageSize=1", "pageSize=100", "pageSize=100&page=2")) {
      var page = c.get(USERS + "?" + query);
      assertThat(page.required("total").asInt()).isEqualTo(101);
      assertThat(page.required("items")).hasSize(query.equals("pageSize=100") ? 100 : 1);
    }
    assertThat(c.get(USERS + "?keyword=b").required("total").asInt()).isEqualTo(100);
    for (int length : List.of(100, 101, 127, 128)) {
      assertThat(c.get(USERS + "?keyword=" + "b".repeat(length)).required("total").asInt()).isZero();
    }
    for (String query : List.of("keyword=", "keyword=" + "b".repeat(129), "departmentId=0",
        "roleId=0", "status=UNKNOWN", "includeChildren=abc")) {
      c.reject("GET", USERS + "?" + query, null, 400);
    }
  }

  @Test
  @DisplayName("BE-R5d-01、BE-R5d-02 修改资料和账号长度边界")
  default void editProfile() throws Exception {
    var c = client();
    long id = c.create(USERS, registration("original", 1));
    long role = c.newRole("成员", 1L);
    c.assign(id, role);
    String path = USERS + "/" + id;
    String account = "original";
    for (int length : List.of(1, 23, 24)) {
      var values = user(account, 1);
      values.put("name", "名".repeat(length));
      values.put("phone", "1".repeat(length));
      c.put(path, values);
      var saved = c.get(path);
      assertThat(saved.required("id").asLong()).isEqualTo(id);
      assertThat(saved.required("name").asText()).isEqualTo(values.get("name"));
      assertThat(saved.required("phone").asText()).isEqualTo(values.get("phone"));
      assertThat(saved.required("status").asText()).isEqualTo("ACTIVE");
      assertThat(saved.at("/roleIds/0").asLong()).isEqualTo(role);
    }
    for (int length : List.of(1, 31, 32)) {
      account = "a".repeat(length);
      var values = user(account, 1);
      c.put(path, values);
      assertThat(c.get(path).required("username").asText()).isEqualTo(account);
    }
  }

  @Test
  @DisplayName("BE-R5i-05、BE-R5i-06、BE-R5i-07 非法名单、动作与不存在的批量操作对象")
  default void batchInput() throws Exception {
    var c = client();
    String path = API + "user-role-assignments";
    long user = c.create(USERS, registration("candidate", 1));
    long role = c.newRole("候选");
    for (String key : List.of("userIds", "roleIds", "action")) {
      var body = new java.util.HashMap<String, Object>();
      body.put("userIds", List.of(user));
      body.put("roleIds", List.of(role));
      body.put("action", "GRANT");
      body.remove(key);
      c.reject("POST", path, body, 400);
      body.put(key, null);
      c.reject("POST", path, body, 400);
      if (key.equals("action")) {
        for (String action : List.of("grant", "UNKNOWN")) {
          body.put(key, action);
          c.reject("POST", path, body, 400);
        }
      } else {
        for (var invalid : List.of(List.of(), List.of(1, 1), List.of(-1), List.of(0), Arrays.asList(1, null))) {
          body.put(key, invalid);
          c.reject("POST", path, body, 400);
        }
        body.put(key, List.of(key.equals("userIds") ? user : role, 9999L));
        c.reject("POST", path, body, 404);
        assertThat(c.get(USERS + "/" + user).required("roleIds")).isEmpty();
      }
    }
  }

  @Test
  @DisplayName("BE-R5-08、BE-R5-09、BE-R5-10、BE-R5-11、BE-R5-12 修改资料时校验账号、姓名、电话和部门，拒绝越权字段")
  default void updateInput() throws Exception {
    var c = client();
    long id = c.create(USERS, registration("member", 1));
    String path = USERS + "/" + id;
    var original = c.get(path);
    var fields = Map.of("username", List.of("", "a b", "x".repeat(33)),
        "name", List.of("", "  ", "名".repeat(25)), "phone", List.of("", " ", "1".repeat(25)),
        "departmentId", List.of(-1, 0, "x"));
    for (var entry : fields.entrySet()) {
      var data = user("member", 1);
      data.remove(entry.getKey());
      c.reject("PUT", path, data, 400);
      data.put(entry.getKey(), null);
      c.reject("PUT", path, data, 400);
      for (Object bad : entry.getValue()) {
        data.put(entry.getKey(), bad);
        c.reject("PUT", path, data, 400);
      }
    }
    for (var key : List.of("roleIds", "status", "initialPassword")) {
      var data = user("member", 1);
      data.put(key, "roleIds".equals(key) ? List.of(1) : "DISABLED");
      c.reject("PUT", path, data, 400);
    }
    assertThat(c.get(path)).isEqualTo(original);
    c.assign(id, c.newRole("登录", 1L));
    c.login("member", CENTER);
  }

  @Test
  @DisplayName("BE-R5a-01 范围内 21 人，首页、末页和越界页分别返回 20、1、0 人")
  default void scopedPage() throws Exception {
    var c = client();
    long branch = c.department("分部", 1);
    long manager = c.create(USERS, registration("local", branch));
    c.assign(manager, 1L);
    c.create(USERS, registration("outside", 1));
    var expected = new ArrayList<Long>();
    expected.add(manager);
    for (int i = 0; i < 20; i++) {
      expected.add(c.create(USERS, registration("local" + i, branch)));
    }
    String token = c.login("local", CENTER);
    var seen = new ArrayList<Long>();
    for (int page = 1; page <= 3; page++) {
      String uri = page == 1 ? USERS : USERS + "?page=" + page;
      var result = c.call(token, "GET", uri, null, 200);
      assertThat(result.required("page").asInt()).isEqualTo(page);
      assertThat(result.required("pageSize").asInt()).isEqualTo(20);
      assertThat(result.required("total").asInt()).isEqualTo(21);
      assertThat(result.required("items")).hasSize(List.of(20, 1, 0).get(page - 1));
      for (var item : result.required("items")) {
        assertThat(item.required("departmentId").asLong()).isEqualTo(branch);
        seen.add(item.required("id").asLong());
      }
    }
    assertThat(seen).containsExactlyElementsOf(expected);
  }

  @Test
  @DisplayName("BE-R5a-06 按角色筛选只返回直接持有者")
  default void directFilter() throws Exception {
    var c = client();
    long top = c.department("甲", 1);
    long child = c.department("丙", top);
    long first = c.create(USERS, registration("direct", top));
    long second = c.create(USERS, registration("indirect", child));
    long role = c.newRole("上级");
    long via = c.create(ROLES, role("下级", List.of(role), List.of()));
    c.assign(first, role);
    c.assign(second, via);
    var page = c.get(USERS + "?roleId=" + role);
    assertThat(page.required("total").asInt()).isOne();
    assertThat(page.at("/items/0/id").asLong()).isEqualTo(first);
  }

  @Test
  @DisplayName("BE-R5d-04 同时修改资料和密码，新密码生效且原会话可用")
  default void updateUserPassword() throws Exception {
    MvcContract c = client();
    long id = c.create(USERS, registration("staff", 1));
    long role = c.newRole("员工", 1L);
    c.assign(id, role);
    String session = c.login("staff", CENTER);
    String path = USERS + "/" + id;
    String password = " changed-login ";
    Map<String, Object> data = user("staff", 1);
    data.put("name", "新姓名");
    data.put("password", password);
    JsonNode saved = c.put(path, data);

    assertThat(saved.required("name").asText()).isEqualTo("新姓名");
    assertThat(saved.at("/roleIds/0").asLong()).isEqualTo(role);
    assertThat(c.get(path)).isEqualTo(saved);
    String hash = c.users.findById(id).orElseThrow().getPasswordHash();
    for (JsonNode result : List.of(saved, c.get(USERS))) {
      assertThat(result.toString()).doesNotContain("password", "initialPassword", password, hash);
    }
    c.call(session, "GET", "/auth/me", null, 200);
    c.call(null, "POST", "/auth/login", Map.of("username", "staff", "password", PASSWORD,
        "systems", List.of(CENTER)), 401);
    c.call(null, "POST", "/auth/login", Map.of("username", "staff", "password", password,
        "systems", List.of(CENTER)), 200);
    c.login("admin", CENTER);
  }

  @Test
  @DisplayName("BE-R5d-05 省略密码或传 null 时保留原摘要，单独修改密码后按新密码登录")
  default void keepUserPassword() throws Exception {
    MvcContract c = client();
    long id = c.create(USERS, registration("member", 1));
    c.assign(id, c.newRole("员工", 1L));
    String path = USERS + "/" + id;
    String hash = c.users.findById(id).orElseThrow().getPasswordHash();
    Map<String, Object> data = user("member", 1);
    data.put("phone", "10086");
    c.put(path, data);
    assertThat(c.users.findById(id).orElseThrow().getPasswordHash()).isEqualTo(hash);
    data.put("password", null);
    JsonNode before = c.put(path, data);
    assertThat(c.users.findById(id).orElseThrow().getPasswordHash()).isEqualTo(hash);
    c.login("member", CENTER);

    data.put("password", "x");
    assertThat(c.put(path, data)).isEqualTo(before);
    c.call(null, "POST", "/auth/login", Map.of("username", "member", "password", "x",
        "systems", List.of(CENTER)), 200);
  }

  @Test
  @DisplayName("BE-R5d-06 密码为空、超过 BCrypt 字节上限或用户名冲突时不改变任何资料")
  default void rejectPasswordChange() throws Exception {
    MvcContract c = client();
    long id = c.create(USERS, registration("staff", 1));
    String path = USERS + "/" + id;
    JsonNode original = c.get(path);
    String hash = c.users.findById(id).orElseThrow().getPasswordHash();
    Map<String, Object> data = user("staff", 1);
    data.put("phone", "10086");
    data.put("password", "");
    c.reject("PUT", path, data, 400);
    String limit = "密".repeat(24);
    data.put("password", limit + "x");
    JsonNode error = c.reject("PUT", path, data, 400);
    assertThat(error.required("code").asText()).isEqualTo("INVALID_INPUT");
    assertThat(error.toString()).doesNotContain(limit);
    data.put("username", "admin");
    data.put("password", "rejected-change");
    c.reject("PUT", path, data, 409);
    assertThat(c.get(path)).isEqualTo(original);
    assertThat(c.users.findById(id).orElseThrow().getPasswordHash()).isEqualTo(hash);
    data.put("username", "staff");
    data.put("password", limit);
    c.put(path, data);
    assertThat(c.users.findById(id).orElseThrow().getPasswordHash()).isNotEqualTo(hash);
  }

  /** 账号资料合法和拥有目标应用的实际登录权限是两个独立条件。 */
  @Test
  @DisplayName("BE-R5c-07 非数字电话可保存，新账号取得登录授权后才可使用初始密码")
  default void loginAfterFirstGrant() throws Exception {
    MvcContract c = client();
    Map<String, Object> input = registration("first", 1);
    input.put("phone", "分机A-23");
    long id = c.create(USERS, input);
    JsonNode saved = c.get(USERS + "/" + id);
    assertThat(saved.required("phone").asText()).isEqualTo("分机A-23");
    assertThat(saved.required("status").asText()).isEqualTo("ACTIVE");
    assertThat(saved.required("roleIds")).isEmpty();
    c.call(null, "POST", "/auth/login", Map.of("username", "first", "password", PASSWORD,
        "systems", List.of(CENTER)), 403);
    assertThat(c.db.queryForObject("select count(*) from sys_session where user_id=?", Integer.class, id)).isZero();
    c.assign(id, c.newRole("允许登录", 1L));
    c.login("first", CENTER);
  }

  /** 两个应用各保留一条旧会话，改密后再分别使用新旧密码发起登录。 */
  @Test
  @DisplayName("BE-R5d-07 71 字节的新密码对两个应用生效，旧密码失效但已有会话保留")
  default void passwordAcrossApplications() throws Exception {
    MvcContract c = client();
    long app = c.application("books");
    long login = c.create(APPS + "/" + app + "/permissions", permission("application:login", "BUTTON", null));
    long id = c.create(USERS, registration("reader", 1));
    c.assign(id, c.newRole("两个应用", 1L, login));
    String center = c.login("reader", CENTER);
    String books = c.login("reader", "books");
    String replacement = "密".repeat(23) + "ab";
    Map<String, Object> input = user("reader", 1);
    input.put("password", replacement);
    c.put(USERS + "/" + id, input);

    for (String appCode : List.of(CENTER, "books")) {
      c.call(null, "POST", "/auth/login", Map.of("username", "reader", "password", PASSWORD,
          "systems", List.of(appCode)), 401);
      c.call(null, "POST", "/auth/login", Map.of("username", "reader", "password", replacement,
          "systems", List.of(appCode)), 200);
    }
    for (String token : List.of(center, books)) {
      assertThat(c.call(token, "GET", "/auth/me", null, 200).required("no").asText()).isEqualTo("reader");
    }
  }

  /** 用另一个管理员复查停用结果，并判断恢复启用后原令牌是否仍可用。 */
  @Test
  @DisplayName("BE-R5f-05 有角色时不能删除本人，自行停用后会话被拒，恢复后原会话可用")
  default void selfManagement() throws Exception {
    MvcContract c = client();
    long id = c.create(USERS, registration("otheradmin", 1));
    c.assign(id, 1L);
    String token = c.login("otheradmin", CENTER);
    String path = USERS + "/" + id;
    JsonNode before = c.get(path);
    assertThat(c.call(token, "DELETE", path, null, 409).required("code").asText()).isEqualTo("CONFLICT");
    assertThat(c.get(path)).isEqualTo(before);
    c.call(token, "PATCH", path + "/status", Map.of("status", "DISABLED"), 200);
    c.call(token, "GET", "/auth/me", null, 401);
    JsonNode disabled = c.get(path);
    assertThat(disabled.required("status").asText()).isEqualTo("DISABLED");
    assertThat(disabled.required("roleIds")).isEqualTo(before.required("roleIds"));
    c.status(path, "ACTIVE");
    assertThat(c.call(token, "GET", path, null, 200)).isEqualTo(before);
  }

  /** 同一父角色对甲是直接分配，对乙只有继承路径。穿插不存在的角色检查整批回滚。 */
  @Test
  @DisplayName("BE-R5i-13 批量撤销只报告直接分配变化，含不存在角色时整批保留")
  default void revokeInheritedBatch() throws Exception {
    MvcContract c = client();
    long parent = c.newRole("查阅", 1L);
    long child = c.create(ROLES, role("编辑", List.of(parent), List.of()));
    long first = c.create(USERS, registration("first", 1));
    long second = c.create(USERS, registration("second", 1));
    c.assign(first, child, parent);
    c.assign(second, child);
    String path = API + "user-role-assignments";
    Map<String, Object> body = new java.util.HashMap<>();
    body.put("action", "REVOKE");
    body.put("userIds", List.of(first, second));
    body.put("roleIds", List.of(parent, 99999L));
    c.reject("POST", path, body, 404);
    assertThat(c.get(USERS + "/" + first).required("roleIds")).extracting(item -> item.asLong())
        .containsExactlyInAnyOrder(child, parent);
    assertThat(c.get(USERS + "/" + second).required("roleIds")).extracting(item -> item.asLong())
        .containsExactly(child);

    body.put("roleIds", List.of(parent));
    assertThat(c.call(c.token, "POST", path, body, 200).required("changedUserIds"))
        .extracting(item -> item.asLong()).containsExactly(first);
    assertThat(c.call(c.token, "POST", path, body, 200).required("changedUserIds")).isEmpty();
    for (long id : List.of(first, second)) {
      String user = USERS + "/" + id;
      assertThat(c.get(user).required("roleIds")).extracting(item -> item.asLong()).containsExactly(child);
      assertThat(c.get(user + "/authorization").at("/permissions/0/effective").booleanValue()).isTrue();
    }
  }

  /** 操作者只有登录和用户授权菜单两项权限，不能加载用户或角色目录。 */
  @Test
  @DisplayName("BE-R5j-10 未授权查看用户目录时仍可按编号查范围内授权，范围外和授权写入均拒绝")
  default void authorizationByIdOnly() throws Exception {
    MvcContract c = client();
    long branch = c.department("分部", 1);
    long reader = c.create(USERS, registration("reader", branch));
    long target = c.create(USERS, registration("target", branch));
    c.assign(reader, c.newRole("只读授权", 1L, 25L));
    c.assign(target, c.newRole("普通成员", 1L));
    String token = c.login("reader", CENTER);
    String path = USERS + "/" + target;
    c.call(token, "GET", USERS, null, 403);
    c.call(token, "GET", ROLES, null, 403);
    c.call(token, "GET", path, null, 403);
    JsonNode expected = c.get(path + "/authorization");
    assertThat(c.call(token, "GET", path + "/authorization", null, 200)).isEqualTo(expected);
    c.call(token, "GET", USERS + "/1/authorization", null, 403);
    c.call(token, "PUT", path + "/roles", Map.of("roleIds", List.of()), 403);
    assertThat(c.get(path + "/authorization")).isEqualTo(expected);
  }
}
