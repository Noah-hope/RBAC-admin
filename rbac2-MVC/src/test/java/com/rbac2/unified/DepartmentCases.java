package com.rbac2.unified;

import static com.rbac2.unified.MvcContract.*;
import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

interface DepartmentCases extends ContractFixture {
  @Test
  @DisplayName("BE-R4a-01、BE-R4a-02、BE-R4b-01、BE-R4b-02、BE-R4c-01 创建多层部门，列表和详情返回相同的父子关系")
  default void departmentTree() throws Exception {
    var c = client();
    var root = c.get(DEPS + "/1");
    assertThat(root.required("parentId").isNull()).isTrue();
    assertThat(c.get(DEPS)).containsExactly(root);
    long a = c.department("甲", 1);
    long b = c.department("乙", 1);
    long middle = c.department("丙", a);
    long leaf = c.department("丁", middle);
    var branch = c.get(DEPS + "/" + middle);
    var end = c.get(DEPS + "/" + leaf);
    assertThat(branch.required("parentId").asLong()).isEqualTo(a);
    assertThat(end.required("parentId").asLong()).isEqualTo(middle);
    assertThat(c.get(DEPS)).containsExactlyInAnyOrder(root, c.get(DEPS + "/" + a), c.get(DEPS + "/" + b), branch, end);
  }

  @Test
  @DisplayName("BE-R4-05、BE-R4-06、BE-R4-07、BE-R4-08、BE-R4c-02 校验部门名称、上级编号和请求结构，失败时不保存")
  default void departmentInput() throws Exception {
    var c = client();
    for (String name : List.of("", " ".repeat(24), "名".repeat(25))) {
      c.reject("POST", DEPS, Map.of("name", name, "parentId", 1), 400);
      c.reject("PUT", DEPS + "/1", Map.of("name", name, "parentId", 1), 400);
    }
    for (Object value : List.of(-1, 0, "x")) {
      c.reject("POST", DEPS, Map.of("name", "甲", "parentId", value), 400);
      c.reject("PUT", DEPS + "/1", Map.of("name", "甲", "parentId", value), 400);
    }
    for (var data : List.of(Map.of("name", "甲"), Map.of("parentId", 1),
        Map.of("name", "甲", "parentId", 1, "id", 5))) {
      c.reject("POST", DEPS, data, 400);
      c.reject("PUT", DEPS + "/1", data, 400);
    }
    var missing = c.json.createObjectNode().putNull("name").put("parentId", 1);
    c.reject("POST", DEPS, missing, 400);
    c.reject("PUT", DEPS + "/1", missing, 400);
    assertThat(c.get(DEPS)).hasSize(1);
    long parent = c.department("甲", 1);
    for (int length : List.of(23, 24)) {
      String name = "名".repeat(length);
      long leaf = c.department(name, parent);
      var saved = c.get(DEPS + "/" + leaf);
      assertThat(saved.required("name").asText()).isEqualTo(name);
      assertThat(saved.required("parentId").asLong()).isEqualTo(parent);
    }
  }

  @Test
  @DisplayName("BE-R4c-03、BE-R4d-01、BE-R4e-07、BE-R4e-08 不能增加第二个根或把根挂到其他节点")
  default void uniqueRoot() throws Exception {
    var c = client();
    var root = c.json.createObjectNode().put("name", "根").putNull("parentId");
    c.reject("POST", DEPS, root, 409);
    assertThat(c.put(DEPS + "/1", root).required("name").asText()).isEqualTo("根");
    long child = c.department("分部", 1);
    c.reject("PUT", DEPS + "/1", Map.of("name", "错误", "parentId", child), 409);
    c.reject("PUT", DEPS + "/" + child, root, 409);
    assertThat(c.get(DEPS + "/1").required("parentId").isNull()).isTrue();
    assertThat(c.get(DEPS + "/" + child).required("parentId").asLong()).isOne();
  }

  @Test
  @DisplayName("BE-R4c-04、BE-R4d-03、BE-R4e-04、BE-R4e-05、BE-R4e-06、BE-R4e-09 自身、直接下级与间接下级均不能作为上级")
  default void departmentCycle() throws Exception {
    var c = client();
    long a = c.department("甲", 1);
    long b = c.department("乙", a);
    long d = c.department("丙", b);
    String target = DEPS + "/" + a;
    var original = c.get(target);
    for (long parent : List.of(a, b, d)) {
      c.reject("PUT", target, Map.of("name", "错误", "parentId", parent), 409);
      assertThat(c.get(target)).isEqualTo(original);
    }
    var absent = Map.of("name", "错误", "parentId", 9999);
    c.reject("POST", DEPS, absent, 404);
    c.reject("PUT", target, absent, 404);
    c.reject("PUT", DEPS + "/9999", Map.of("name", "甲", "parentId", 1), 404);
    assertThat(c.get(target)).isEqualTo(original);
  }

  @Test
  @DisplayName("BE-R4d-02、BE-R4e-01、BE-R4e-02 整支迁移保留下级及用户归属")
  default void moveBranch() throws Exception {
    var c = client();
    long a = c.department("甲", 1);
    long b = c.department("乙", 1);
    long child = c.department("丙", a);
    long leaf = c.department("丁", child);
    long one = c.create(USERS, registration("one", child));
    long two = c.create(USERS, registration("two", leaf));
    String uri = DEPS + "/" + child;
    c.put(uri, Map.of("name", "新名", "parentId", b));
    assertThat(c.get(uri).required("name").asText()).isEqualTo("新名");
    assertThat(c.get(uri).required("parentId").asLong()).isEqualTo(b);
    assertThat(c.get(DEPS + "/" + leaf).required("parentId").asLong()).isEqualTo(child);
    assertThat(c.get(USERS + "/" + one).required("departmentId").asLong()).isEqualTo(child);
    assertThat(c.get(USERS + "/" + two).required("departmentId").asLong()).isEqualTo(leaf);
    c.put(uri, Map.of("name", "新名", "parentId", 1));
    assertThat(c.get(uri).required("parentId").asLong()).isOne();
    c.put(uri, Map.of("name", "名".repeat(24), "parentId", 1));
    var updated = c.get(uri);
    assertThat(updated.required("name").asText()).isEqualTo("名".repeat(24));
    assertThat(updated.required("id").asLong()).isEqualTo(child);
    assertThat(updated.required("parentId").asLong()).isOne();
    assertThat(c.get(DEPS + "/" + leaf).required("parentId").asLong()).isEqualTo(child);
    assertThat(c.get(USERS + "/" + one).required("departmentId").asLong()).isEqualTo(child);
  }

  @Test
  @DisplayName("BE-R4f-01、BE-R4f-02、BE-R4f-03、BE-R4f-04、BE-R4f-05、BE-R4f-06 根部门和受引用部门禁止删除，调走最后一名用户后可删除")
  default void deleteDepartment() throws Exception {
    var c = client();
    c.reject("DELETE", DEPS + "/1", null, 409);
    assertThat(c.get(DEPS + "/1").required("id").asLong()).isOne();
    long id = c.department("父", 1);
    String path = DEPS + "/" + id;
    long leaf = c.department("子", id);
    var withChild = c.reject("DELETE", path, null, 409);
    assertThat(withChild.required("detail").asText()).contains("下级");
    assertThat(c.get(DEPS + "/" + leaf).required("parentId").asLong()).isEqualTo(id);
    long u = c.create(USERS, registration("member", id));
    var blocked = c.reject("DELETE", path, null, 409);
    assertThat(blocked.required("detail").asText()).isNotBlank();
    assertThat(c.get(DEPS + "/" + leaf).required("parentId").asLong()).isEqualTo(id);
    assertThat(c.get(USERS + "/" + u).required("departmentId").asLong()).isEqualTo(id);
    c.delete(DEPS + "/" + leaf);
    for (String state : List.of("ACTIVE", "DISABLED")) {
      if (state.equals("DISABLED")) {
        c.status(USERS + "/" + u, state);
      }
      var withUser = c.reject("DELETE", path, null, 409);
      assertThat(withUser.required("detail").asText()).contains("用户");
      assertThat(c.get(USERS + "/" + u).required("departmentId").asLong()).isEqualTo(id);
    }
    c.put(USERS + "/" + u, user("member", 1));
    c.delete(path);
    assertThat(c.get(DEPS)).hasSize(1);
    assertThat(c.get(USERS + "/" + u).required("departmentId").asLong()).isOne();
  }

  @Test
  @DisplayName("BE-R4a-03、BE-R4e-03、BE-R5b-01、BE-R5e-05 部门整支迁移和管理者调动后旧会话即时更新范围")
  default void movingScope() throws Exception {
    var c = client();
    long a = c.department("甲", 1);
    long b = c.department("乙", 1);
    long child = c.department("丙", a);
    long leaf = c.department("丁", child);
    long left = c.create(USERS, registration("left", a));
    long right = c.create(USERS, registration("right", b));
    long first = c.create(USERS, registration("first", child));
    long second = c.create(USERS, registration("second", leaf));
    c.assign(left, 1L);
    c.assign(right, 1L);
    String managerA = c.login("left", CENTER);
    String managerB = c.login("right", CENTER);
    assertThat(c.call(managerA, "GET", DEPS, null, 200)).isEqualTo(c.get(DEPS));
    assertThat(c.call(managerB, "GET", DEPS, null, 200)).isEqualTo(c.get(DEPS));
    for (long id : List.of(first, second)) {
      String path = USERS + "/" + id;
      c.call(managerA, "GET", path, null, 200);
      c.call(managerB, "GET", path, null, 403);
      c.get(path);
    }
    c.put(DEPS + "/" + child, Map.of("name", "丙", "parentId", b));
    for (long id : List.of(first, second)) {
      String path = USERS + "/" + id;
      c.call(managerA, "GET", path, null, 403);
      c.call(managerB, "GET", path, null, 200);
      c.get(path);
    }
    c.call(managerA, "GET", USERS + "/" + right, null, 403);
    c.put(USERS + "/" + left, user("left", b));
    c.call(managerA, "GET", USERS + "/" + second, null, 200);
    c.call(managerA, "GET", USERS + "/" + right, null, 200);
  }

  @Test
  @DisplayName("BE-R4-09 两个关联权限只需具备其一")
  default void departmentAnyGrant() throws Exception {
    var c = client();
    String base = APPS + "/1";
    long first = c.create(base + "/permissions", permission("team:view", "BUTTON", null));
    long second = c.create(base + "/permissions", permission("org:view", "BUTTON", null));
    var apis = c.get(base + "/apis?keyword=listDepartments");
    long api = apis.at("/items/0/id").asLong();
    assertThat(apis.at("/items/0/operationId").asText()).isEqualTo("listDepartments");
    c.put(base + "/apis/" + api, Map.of("operationId", "listDepartments", "path", DEPS,
        "httpMethod", "GET", "permissionIds", List.of(first, second)));
    long id = c.create(USERS, registration("viewer", 1));
    for (long perm : List.of(first, second)) {
      c.assign(id, c.newRole("角色" + perm, 1L, perm));
      var tree = c.call(c.login("viewer", CENTER), "GET", DEPS, null, 200);
      assertThat(tree).hasSize(1);
      assertThat(tree.at("/0/id").asLong()).isOne();
    }
  }
}
