package com.rbac2.unified;

import static com.rbac2.unified.MvcContract.*;
import static org.assertj.core.api.Assertions.assertThat;

import com.fasterxml.jackson.databind.JsonNode;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

interface ConstraintCases extends ContractFixture {
  private static Map<String, Object> limit(String target, long id, long max) {
    return Map.of("name", "数量限制", "targetType", target, "kind", "CARDINALITY", "memberId", id, "maxCount", max);
  }

  private static Map<String, Object> mutex(String target, Long... ids) {
    return Map.of("name", "互斥", "targetType", target, "kind", "MUTEX", "memberIds", List.of(ids));
  }

  private static Map<String, Object> requires(String target, long dependent, Long... required) {
    return Map.of("name", "共现", "targetType", target, "kind", "COOCCURRENCE",
        "dependentId", dependent, "requiredIds", List.of(required));
  }

  private static void violation(JsonNode error, long rule) {
    assertThat(error.required("code").asText()).isEqualTo("CONSTRAINT_VIOLATION");
    assertThat(error.required("violations")).extracting(item -> item.required("ruleId").asLong()).contains(rule);
  }

  @Test
  @DisplayName("BE-R10-01 先超过上限，再恰好达到上限")
  default void batchLimit() throws Exception {
    var c = client();
    long role = c.newRole("名额");
    long a = c.create(USERS, registration("one", 1));
    long b = c.create(USERS, registration("two", 1));
    long rule = c.create(RULES, limit("UR", role, 1));
    var request = Map.of("userIds", List.of(a, b), "roleIds", List.of(role), "action", "GRANT");
    var error = c.reject("POST", API + "user-role-assignments", request, 409);
    violation(error, rule);
    for (long id : List.of(a, b)) {
      assertThat(c.get(USERS + "/" + id).required("roleIds")).isEmpty();
    }
    c.call(c.token, "POST", API + "user-role-assignments", Map.of("userIds", List.of(a),
        "roleIds", List.of(role), "action", "GRANT"), 200);
    assertThat(c.get(USERS + "/" + a).at("/roleIds/0").asLong()).isEqualTo(role);
  }

  @Test
  @DisplayName("BE-R5h-07、BE-R5h-09、BE-R10-02、BE-R10-03 有效角色互斥与共现，拒绝后保留原配置")
  default void userRules() throws Exception {
    var c = client();
    long a = c.newRole("甲");
    long b = c.newRole("乙");
    long d = c.newRole("丙");
    long child = c.create(ROLES, role("继承甲", List.of(a), List.of()));
    long user = c.create(USERS, registration("constrained", 1));
    long mutex = c.create(RULES, mutex("UR", a, b));
    long requires = c.create(RULES, requires("UR", d, a));
    String path = USERS + "/" + user;
    c.assign(user);
    assertThat(c.get(path).required("roleIds")).isEmpty();
    c.assign(user, b);
    for (long id : List.of(a, child)) {
      violation(c.reject("PUT", path + "/roles", Map.of("roleIds", List.of(b, id)), 409), mutex);
    }
    violation(c.reject("PUT", path + "/roles", Map.of("roleIds", List.of(d)), 409), requires);
    assertThat(c.get(path).at("/roleIds/0").asLong()).isEqualTo(b);
    c.assign(user, d, a);
    c.assign(user, d, child);
    assertThat(c.get(path).required("roleIds")).hasSize(2);
  }

  @Test
  @DisplayName("BE-R10-04、BE-R10-05、BE-R10-06 权限基数只计算直接持有者，互斥和共现检查有效权限")
  default void permissionRules() throws Exception {
    var c = client();
    String path = APPS + "/" + c.application("rules") + "/permissions";
    long a = c.create(path, permission("a", "BUTTON", null));
    long b = c.create(path, permission("b", "BUTTON", null));
    long d = c.create(path, permission("d", "BUTTON", null));
    long direct = c.newRole("甲", a);
    long role = c.newRole("乙");
    long limit = c.create(RULES, limit("RP", a, 1));
    long mutex = c.create(RULES, mutex("RP", a, b));
    long requires = c.create(RULES, requires("RP", d, b));
    String uri = ROLES + "/" + role;
    c.put(uri, role("乙", List.of(), List.of()));
    violation(c.reject("PUT", uri, role("乙", List.of(), List.of(a)), 409), limit);
    violation(c.reject("PUT", uri, role("乙", List.of(direct), List.of(b)), 409), mutex);
    violation(c.reject("PUT", uri, role("乙", List.of(), List.of(d)), 409), requires);
    assertThat(c.get(uri).required("permissionIds")).isEmpty();
    assertThat(c.get(uri).required("parentRoleIds")).isEmpty();
    c.put(uri, role("乙", List.of(direct), List.of()));
    c.put(uri, role("乙", List.of(), List.of(d, b)));
    assertThat(c.get(uri).required("permissionIds")).hasSize(2);
  }

  @Test
  @DisplayName("BE-R10-07 基数下界与约束生命周期")
  default void ruleLifecycle() throws Exception {
    var c = client();
    long member = c.newRole("受限");
    long id = c.create(RULES, limit("UR", member, 0));
    String path = RULES + "/" + id;
    assertThat(c.get(path).required("maxCount").asInt()).isZero();
    assertThat(c.get(RULES + "?kind=CARDINALITY").required("total").asLong()).isOne();
    c.reject("DELETE", path, null, 409);
    c.put(path, limit("UR", member, 2));
    assertThat(c.get(path).required("maxCount").asInt()).isEqualTo(2);
    c.status(path, "DISABLED");
    c.status(path, "ACTIVE");
    c.status(path, "DISABLED");
    c.delete(path);
  }

  @Test
  @DisplayName("BE-R10-08 无效规则不入库")
  default void badRule() throws Exception {
    var c = client();
    c.reject("POST", RULES, limit("UR", 1, -1), 400);
    c.reject("POST", RULES, mutex("UR", 1L), 400);
    c.reject("POST", RULES, mutex("UR", 1L, 1L), 400);
    c.reject("POST", RULES, requires("UR", 1), 400);
    assertThat(c.get(RULES).required("total").asLong()).isZero();
  }

  @Test
  @DisplayName("BE-R5i-11、BE-R5i-12 整批增授按最终集合校验，撤销前置角色失败时整批回滚")
  default void batchCooccurrence() throws Exception {
    var c = client();
    long parent = c.newRole("前置");
    long child = c.newRole("依赖");
    long a = c.create(USERS, registration("one", 1));
    long b = c.create(USERS, registration("two", 1));
    long rule = c.create(RULES, requires("UR", child, parent));
    String path = API + "user-role-assignments";
    var grant = Map.of("userIds", List.of(a, b), "roleIds", List.of(child, parent), "action", "GRANT");
    c.call(c.token, "POST", path, grant, 200);
    assertThat(c.get(USERS + "/" + a).required("roleIds")).hasSize(2);
    assertThat(c.get(USERS + "/" + b).required("roleIds")).hasSize(2);
    c.assign(a, parent);
    var revoke = Map.of("userIds", List.of(a, b), "roleIds", List.of(parent), "action", "REVOKE");
    violation(c.reject("POST", path, revoke, 409), rule);
    assertThat(c.get(USERS + "/" + a).at("/roleIds/0").asLong()).isEqualTo(parent);
    assertThat(c.get(USERS + "/" + b).required("roleIds")).hasSize(2);
  }

  @Test
  @DisplayName("BE-R5f-03、BE-R7e-06 恢复用户和应用前重新检查约束")
  default void enableConflict() throws Exception {
    var c = client();
    long r = c.newRole("受限");
    long a = c.create(USERS, registration("one", 1));
    long b = c.create(USERS, registration("two", 1));
    c.assign(a, r);
    c.status(USERS + "/" + a, "DISABLED");
    c.assign(b, r);
    long cap = c.create(RULES, limit("UR", r, 1));
    var activate = Map.of("status", "ACTIVE");
    violation(c.reject("PATCH", USERS + "/" + a + "/status", activate, 409), cap);
    assertThat(c.get(USERS + "/" + a).required("status").asText()).isEqualTo("DISABLED");
    String app = APPS + "/" + c.application("conflict");
    long p = c.create(app + "/permissions", permission("a", "BUTTON", null));
    long q = c.create(app + "/permissions", permission("b", "BUTTON", null));
    long role = c.newRole("原授权", p, q);
    c.status(app, "DISABLED");
    long rule = c.create(RULES, mutex("RP", p, q));
    violation(c.reject("PATCH", app + "/status", activate, 409), rule);
    assertThat(c.get(app).required("status").asText()).isEqualTo("DISABLED");
    assertThat(c.get(ROLES + "/" + role).required("permissionIds")).hasSize(2);
  }

  @Test
  @DisplayName("BE-R5i-09、BE-R5i-10 基数按有效用户去重并接受等于上限的批次")
  default void inheritedLimit() throws Exception {
    var c = client();
    long parent = c.newRole("需计数");
    long child = c.create(ROLES, role("继承", List.of(parent), List.of()));
    long a = c.create(USERS, registration("first", 1));
    long b = c.create(USERS, registration("second", 1));
    long extra = c.create(USERS, registration("third", 1));
    c.assign(a, child);
    long rule = c.create(RULES, limit("UR", parent, 2));
    String path = API + "user-role-assignments";
    var overflow = Map.of("userIds", List.of(b, extra), "roleIds", List.of(parent), "action", "GRANT");
    violation(c.reject("POST", path, overflow, 409), rule);
    assertThat(c.get(RULES + "/" + rule).at("/usage/count").asInt()).isOne();
    for (long id : List.of(b, extra)) {
      assertThat(c.get(USERS + "/" + id).required("roleIds")).isEmpty();
    }
    var request = Map.of("userIds", List.of(a, b), "roleIds", List.of(parent), "action", "GRANT");
    c.call(c.token, "POST", path, request, 200);
    assertThat(c.get(RULES + "/" + rule).at("/usage/count").asInt()).isEqualTo(2);
    assertThat(c.get(USERS + "/" + a).required("roleIds")).extracting(item -> item.asLong())
        .containsExactlyInAnyOrder(parent, child);
    assertThat(c.get(USERS + "/" + b).at("/roleIds/0").asLong()).isEqualTo(parent);
  }

  @Test
  @DisplayName("BE-R10-09 禁止间接循环，即使中间规则停用")
  default void ruleCycle() throws Exception {
    var c = client();
    long a = c.newRole("甲");
    long b = c.newRole("乙");
    long d = c.newRole("丙");
    c.create(RULES, requires("UR", a, b));
    long second = c.create(RULES, requires("UR", b, d));
    c.reject("POST", RULES, requires("UR", d, a), 409);
    c.status(RULES + "/" + second, "DISABLED");
    c.reject("POST", RULES, requires("UR", d, a), 409);
    assertThat(c.get(RULES).required("total").asInt()).isEqualTo(2);
  }

  @Test
  @DisplayName("BE-R10-10 两类基数上限均接受 0 至 2147483647，越界不写入")
  default void maxCountBounds() throws Exception {
    var c = client();
    long role = c.newRole("人数边界");
    String permissions = APPS + "/" + c.application("quota") + "/permissions";
    long permission = c.create(permissions, permission("edit", "BUTTON", null));
    long max = Integer.MAX_VALUE;
    for (String target : List.of("UR", "RP")) {
      long member = target.equals("UR") ? role : permission;
      var before = c.get(RULES);
      for (long invalid : List.of(-1L, max + 1)) {
        var error = c.reject("POST", RULES, limit(target, member, invalid), 400);
        assertThat(error.required("code").asText()).isEqualTo("INVALID_INPUT");
        assertThat(c.get(RULES)).isEqualTo(before);
      }
      long id = c.create(RULES, limit(target, member, max));
      String uri = RULES + "/" + id;
      assertThat(c.get(uri).required("maxCount").longValue()).isEqualTo(max);
      for (long value : List.of(0L, 1L, max - 1, max)) {
        c.put(uri, limit(target, member, value));
        assertThat(c.get(uri).required("maxCount").longValue()).isEqualTo(value);
      }
      var saved = c.get(uri);
      for (long invalid : List.of(-1L, max + 1)) {
        var error = c.reject("PUT", uri, limit(target, member, invalid), 400);
        assertThat(error.required("code").asText()).isEqualTo("INVALID_INPUT");
        assertThat(c.get(uri)).isEqualTo(saved);
      }
    }
  }

  @Test
  @DisplayName("BE-R10-11 新增上限为 2 的权限基数时，只统计直接获权的角色")
  default void existingPermissionCount() throws Exception {
    var c = client();
    String permissions = APPS + "/" + c.application("existing") + "/permissions";
    for (int count : List.of(1, 2, 3)) {
      long permission = c.create(permissions, permission("edit" + count, "BUTTON", null));
      var direct = new ArrayList<Long>();
      for (int i = 1; i <= count; i++) {
        direct.add(c.newRole("直接" + count + "-" + i, permission));
      }
      c.create(ROLES, role("继承" + count, List.of(direct.getFirst()), List.of()));
      var rule = limit("RP", permission, 2);
      if (count <= 2) {
        long id = c.create(RULES, rule);
        var saved = c.get(RULES + "/" + id);
        assertThat(saved.required("status").asText()).isEqualTo("ACTIVE");
        assertThat(saved.at("/usage/count").asInt()).isEqualTo(count);
        assertThat(saved.at("/usage/holders")).extracting(item -> item.required("id").asLong())
            .containsExactlyInAnyOrderElementsOf(direct);
      } else {
        var before = c.get(RULES);
        JsonNode error = c.reject("POST", RULES, rule, 409);
        assertThat(error.required("code").asText()).isEqualTo("CONSTRAINT_VIOLATION");
        JsonNode violation = error.at("/violations/0");
        assertThat(violation.required("reason").asText()).contains("直接", "3", "2");
        assertThat(violation.at("/conflicts/count").asInt()).isEqualTo(count);
        assertThat(violation.at("/conflicts/holders")).extracting(item -> item.required("id").asLong())
            .containsExactlyInAnyOrderElementsOf(direct);
        assertThat(c.get(RULES)).isEqualTo(before);
        for (long id : direct) {
          assertThat(c.get(ROLES + "/" + id).at("/permissionIds/0").asLong()).isEqualTo(permission);
        }
      }
    }
  }

  @Test
  @DisplayName("BE-R10-12 零名额拒绝首名用户和首个直接获权的角色")
  default void zeroCapacity() throws Exception {
    var c = client();
    long user = c.create(USERS, registration("zero", 1));
    long role = c.newRole("零名额");
    String permissions = APPS + "/" + c.application("zero") + "/permissions";
    long permission = c.create(permissions, permission("view", "BUTTON", null));
    long ur = c.create(RULES, limit("UR", role, 0));
    long rp = c.create(RULES, limit("RP", permission, 0));
    String person = USERS + "/" + user;
    String group = ROLES + "/" + role;
    violation(c.reject("PUT", person + "/roles", Map.of("roleIds", List.of(role)), 409), ur);
    violation(c.reject("PUT", group, role("零名额", List.of(), List.of(permission)), 409), rp);
    assertThat(c.get(person).required("roleIds")).isEmpty();
    assertThat(c.get(group).required("permissionIds")).isEmpty();
    for (long id : List.of(ur, rp)) {
      assertThat(c.get(RULES + "/" + id).required("usage").required("count").asInt()).isZero();
    }
  }

  @Test
  @DisplayName("BE-R10-13、BE-R5h-08 角色共现需要全部前置角色，撤掉其中一项时保留原授权")
  default void requiredRoles() throws Exception {
    var c = client();
    long a = c.newRole("前置甲");
    long b = c.newRole("前置乙");
    long dependent = c.newRole("依赖");
    long user = c.create(USERS, registration("member", 1));
    String path = USERS + "/" + user;
    long rule = c.create(RULES, requires("UR", dependent, a, b));
    c.assign(user, a);
    c.assign(user, a, b, dependent);
    var saved = c.get(path).required("roleIds");
    assertThat(saved).extracting(id -> id.asLong()).containsExactlyInAnyOrder(a, b, dependent);
    for (long keep : List.of(a, b)) {
      var body = Map.of("roleIds", List.of(keep, dependent));
      JsonNode error = c.reject("PUT", path + "/roles", body, 409);
      violation(error, rule);
      assertThat(error.at("/violations/0/reason").asText())
          .contains("依赖", keep == a ? "前置乙" : "前置甲").doesNotContain(keep == a ? "前置甲" : "前置乙");
      assertThat(c.get(path).required("roleIds")).isEqualTo(saved);
    }
  }

  @Test
  @DisplayName("BE-R10-14 权限共现缺少任一前置项时拒绝，可通过继承补齐")
  default void requiredPermissions() throws Exception {
    var c = client();
    String catalog = APPS + "/" + c.application("prerequisites") + "/permissions";
    long a = c.create(catalog, permission("a", "BUTTON", null));
    long b = c.create(catalog, permission("b", "BUTTON", null));
    long dependent = c.create(catalog, permission("d", "BUTTON", null));
    long rule = c.create(RULES, requires("RP", dependent, a, b));
    long parent = c.newRole("前置甲", a);
    long child = c.newRole("业务角色", b);
    String path = ROLES + "/" + child;
    var saved = c.get(path);
    for (long keep : List.of(a, b)) {
      var input = role("业务角色", List.of(), List.of(keep, dependent));
      violation(c.reject("PUT", path, input, 409), rule);
      assertThat(c.get(path)).isEqualTo(saved);
    }
    c.put(path, role("业务角色", List.of(parent), List.of(b, dependent)));
    assertThat(c.get(path + "/authorization").required("permissions"))
        .filteredOn(p -> p.required("effective").asBoolean())
        .extracting(p -> p.required("code").asText()).containsExactlyInAnyOrder("a", "b", "d");
  }

  @Test
  @DisplayName("BE-R10-15 权限直接授权占满名额，停用不释放，解除授权后可启用零上限")
  default void lowerCapacity() throws Exception {
    var c = client();
    String app = APPS + "/" + c.application("seats");
    long permission = c.create(app + "/permissions", permission("read", "BUTTON", null));
    String role = ROLES + "/" + c.newRole("查看", permission);
    long rule = c.create(RULES, limit("RP", permission, 1));
    String path = RULES + "/" + rule;
    for (String item : List.of(role, app + "/permissions/" + permission, app)) {
      c.status(item, "DISABLED");
      assertThat(c.get(path).at("/usage/count").asInt()).isOne();
      c.status(item, "ACTIVE");
    }
    var zero = limit("RP", permission, 0);
    violation(c.reject("PUT", path, zero, 409), rule);
    assertThat(c.get(path).required("maxCount").asInt()).isOne();
    c.status(path, "DISABLED");
    c.put(path, zero);
    violation(c.reject("PATCH", path + "/status", Map.of("status", "ACTIVE"), 409), rule);
    var saved = c.get(path);
    assertThat(saved.required("status").asText()).isEqualTo("DISABLED");
    assertThat(saved.required("maxCount").asInt()).isZero();
    assertThat(c.get(role).at("/permissionIds/0").asLong()).isEqualTo(permission);
    c.put(role, role("查看", List.of(), List.of()));
    c.status(path, "ACTIVE");
    assertThat(c.get(path).required("usage").required("count").asInt()).isZero();
  }

  @Test
  @DisplayName("BE-R10-16 一次分配同时超出名额并触发互斥，须返回两条违规原因")
  default void twoViolations() throws Exception {
    var c = client();
    long a = c.newRole("甲");
    long b = c.newRole("乙");
    long user = c.create(USERS, registration("candidate", 1));
    c.assign(user, a);
    long quota = c.create(RULES, limit("UR", b, 0));
    long conflict = c.create(RULES, mutex("UR", a, b));
    String path = USERS + "/" + user;
    var error = c.reject("PUT", path + "/roles", Map.of("roleIds", List.of(a, b)), 409);
    assertThat(error.required("code").asText()).isEqualTo("CONSTRAINT_VIOLATION");
    var violations = error.required("violations");
    var names = Map.of(quota, "数量限制", conflict, "互斥");
    assertThat(violations).extracting(v -> v.required("ruleId").asLong()).containsExactlyInAnyOrder(quota, conflict);
    assertThat(violations).allSatisfy(v -> {
      assertThat(v.required("ruleName").textValue()).isEqualTo(names.get(v.required("ruleId").asLong()));
      assertThat(v.has("conflicts")).isFalse();
      String reason = v.required("reason").textValue();
      if (v.required("ruleId").asLong() == quota) {
        assertThat(reason).contains("乙", "上限为 0 人", "1 人持有");
      } else {
        assertThat(reason).contains("甲", "乙");
      }
    });
    assertThat(c.get(path).required("roleIds")).extracting(id -> id.asLong()).containsExactly(a);
  }

  @Test
  @DisplayName("BE-R10-17 逐级共现不自动补授，缺少末级前置角色时拒绝变更")
  default void chainedRequirements() throws Exception {
    var c = client();
    long a = c.newRole("甲");
    long b = c.newRole("乙");
    long d = c.newRole("丙");
    c.create(RULES, requires("UR", a, b));
    long rule = c.create(RULES, requires("UR", b, d));
    long user = c.create(USERS, registration("chain", 1));
    String path = USERS + "/" + user;
    var missing = Map.of("roleIds", List.of(a, b));
    violation(c.reject("PUT", path + "/roles", missing, 409), rule);
    assertThat(c.get(path).required("roleIds")).isEmpty();
    c.assign(user, a, b, d);
    violation(c.reject("PUT", path + "/roles", missing, 409), rule);
    assertThat(c.get(path).required("roleIds")).extracting(id -> id.asLong()).containsExactlyInAnyOrder(a, b, d);
  }

  @Test
  @DisplayName("BE-R10-18 设置角色人数上限时全局计数，只展示管理范围内的持有人")
  default void ruleUserConflicts() throws Exception {
    MvcContract c = client();
    long department = c.department("管理部", 1);
    long manager = c.create(USERS, registration("manager", department));
    c.assign(manager, 1L);
    String session = c.login("manager", CENTER);
    long teacher = c.newRole("教师");
    long tutor = c.create(ROLES, role("导师", List.of(teacher), List.of()));
    Map<String, Object> inside = registration("inside", c.department("下属部门", department));
    inside.put("name", "林晓");
    long visible = c.create(USERS, inside);
    Map<String, Object> outside = registration("outside", 1);
    outside.put("name", "范围外用户");
    long hidden = c.create(USERS, outside);
    c.assign(visible, tutor);
    c.assign(hidden, teacher);

    JsonNode error = c.call(session, "POST", RULES, limit("UR", teacher, 1), 409);
    assertThat(error.required("code").asText()).isEqualTo("CONSTRAINT_VIOLATION");
    assertThat(error.required("detail").asText()).isEqualTo("约束设置失败");
    JsonNode item = error.at("/violations/0");
    JsonNode conflicts = item.required("conflicts");
    assertThat(conflicts.required("targetType").asText()).isEqualTo("UR");
    assertThat(conflicts.required("count").asInt()).isEqualTo(2);
    assertThat(conflicts.required("holders")).hasSize(1);
    assertThat(conflicts.at("/holders/0/id").asLong()).isEqualTo(visible);
    assertThat(conflicts.at("/holders/0/name").asText()).isEqualTo("林晓");
    assertThat(item.required("reason").asText()).contains("2", "1");
    assertThat(error.toString()).doesNotContain("范围外用户", "outside");
    c.assign(visible);
    JsonNode hiddenOnly = c.call(session, "POST", RULES, limit("UR", teacher, 0), 409);
    assertThat(hiddenOnly.at("/violations/0/conflicts/count").asInt()).isOne();
    assertThat(hiddenOnly.at("/violations/0/conflicts").required("holders")).isEmpty();
    assertThat(hiddenOnly.toString()).doesNotContain("范围外用户", "outside");
    long supervisor = c.newRole("教研组长");
    c.assign(visible, tutor, supervisor);
    JsonNode missing = c.reject("POST", RULES, requires("UR", teacher, supervisor), 409);
    assertThat(missing.at("/violations/0/conflicts/count").asInt()).isOne();
    assertThat(missing.at("/violations/0/conflicts/holders/0/id").asLong()).isEqualTo(hidden);
    assertThat(missing.at("/violations/0/reason").asText()).contains("教师", "教研组长");
    assertThat(c.get(RULES).required("total").asInt()).isZero();
  }

  @Test
  @DisplayName("BE-R10-19 修改和启用权限互斥规则时，仅列出直接或继承后实际冲突的角色")
  default void ruleRoleConflicts() throws Exception {
    MvcContract c = client();
    String catalog = APPS + "/" + c.application("orders") + "/permissions";
    long submit = c.create(catalog, permission("submit", "BUTTON", null));
    long approve = c.create(catalog, permission("approve", "BUTTON", null));
    long parent = c.newRole("仅提交", submit);
    long direct = c.newRole("直接持有两项", submit, approve);
    long inherited = c.create(ROLES, role("继承后持有两项", List.of(parent), List.of(approve)));
    long rule = c.create(RULES, limit("RP", submit, 2));
    String path = RULES + "/" + rule;
    Map<String, Object> candidate = mutex("RP", submit, approve);
    JsonNode edit = c.reject("PUT", path, candidate, 409);
    assertThat(c.get(path).required("kind").asText()).isEqualTo("CARDINALITY");
    c.status(path, "DISABLED");
    c.put(path, candidate);
    JsonNode enable = c.reject("PATCH", path + "/status", Map.of("status", "ACTIVE"), 409);
    assertThat(c.get(path).required("status").asText()).isEqualTo("DISABLED");
    for (JsonNode error : List.of(edit, enable)) {
      violation(error, rule);
      assertThat(error.at("/violations/0/reason").asText()).contains("访问权限", "#" + submit, "#" + approve);
      JsonNode conflicts = error.at("/violations/0").required("conflicts");
      assertThat(conflicts.required("targetType").asText()).isEqualTo("RP");
      assertThat(conflicts.required("count").asInt()).isEqualTo(2);
      assertThat(conflicts.required("holders")).extracting(h -> h.required("id").asLong())
          .containsExactlyInAnyOrder(direct, inherited);
      assertThat(conflicts.required("holders")).extracting(h -> h.required("name").asText())
          .containsExactlyInAnyOrder("直接持有两项", "继承后持有两项");
    }
  }

  @Test
  @DisplayName("BE-R10-20 单人、批量和角色权限授权失败时返回规则名及具体原因，不返回冲突名单")
  default void assignmentConflictReasons() throws Exception {
    MvcContract c = client();
    long teacher = c.newRole("教师");
    long student = c.newRole("学生");
    long rule = c.create(RULES, mutex("UR", teacher, student));
    long first = c.create(USERS, registration("first", 1));
    long second = c.create(USERS, registration("second", 1));
    c.assign(first, teacher);
    JsonNode single = c.reject("PUT", USERS + "/" + first + "/roles",
        Map.of("roleIds", List.of(teacher, student)), 409);
    JsonNode batch = c.reject("POST", API + "user-role-assignments",
        Map.of("userIds", List.of(first, second), "roleIds", List.of(student), "action", "GRANT"), 409);
    for (JsonNode error : List.of(single, batch)) {
      violation(error, rule);
      assertThat(error.required("detail").asText()).isEqualTo("授权违反约束");
      JsonNode item = error.at("/violations/0");
      assertThat(item.required("ruleName").asText()).isEqualTo("互斥");
      assertThat(item.required("reason").asText()).contains("教师", "学生");
      assertThat(item.has("conflicts")).isFalse();
      assertThat(error.toString()).doesNotContain("测试用户");
    }
    assertThat(c.get(USERS + "/" + second).required("roleIds")).isEmpty();

    String catalog = APPS + "/" + c.application("reports") + "/permissions";
    Map<String, Object> read = permission("read", "BUTTON", null);
    read.put("name", "查看报表");
    long required = c.create(catalog, read);
    long export = c.create(catalog, permission("export", "BUTTON", null));
    long dependency = c.create(RULES, requires("RP", export, required));
    JsonNode failure = c.reject("PUT", ROLES + "/" + teacher, role("教师", List.of(), List.of(export)), 409);
    violation(failure, dependency);
    JsonNode item = failure.at("/violations/0");
    assertThat(item.required("ruleName").asText()).isEqualTo("共现");
    assertThat(item.required("reason").asText()).contains("查看报表");
    assertThat(item.has("conflicts")).isFalse();
    assertThat(failure.toString()).doesNotContain("教师");
  }

  @Test
  @DisplayName("BE-R10-21 约束按名称、关系、类型和状态组合筛选，列表和详情区分三类成员")
  default void ruleSearchAndDetails() throws Exception {
    MvcContract c = client();
    long a = c.newRole("主讲");
    long b = c.newRole("助教");
    long user = c.create(USERS, registration("lecturer", 1));
    c.assign(user, a);
    Map<String, Object> input = new HashMap<>(limit("UR", a, 2));
    input.put("name", "Course 上限");
    long first = c.create(RULES, input);
    long second = c.create(RULES, mutex("UR", a, b));
    long third = c.create(RULES, requires("UR", b, a));
    c.status(RULES + "/" + second, "DISABLED");
    String query = RULES + "?keyword=cOuRsE&targetType=UR&kind=CARDINALITY&status=ACTIVE";
    JsonNode result = c.get(query + "&pageSize=1");
    assertThat(result.required("total").asInt()).isOne();
    assertThat(result.at("/items/0/id").asLong()).isEqualTo(first);
    assertThat(result.at("/items/0/usage/count").asLong()).isOne();
    assertThat(result.at("/items/0/maxCount").asInt()).isEqualTo(2);
    assertThat(c.get(RULES + "/" + first).at("/usage/holders/0/id").asLong()).isEqualTo(user);
    assertThat(c.get(RULES + "/" + second).required("memberIds")).extracting(JsonNode::asLong)
        .containsExactlyInAnyOrder(a, b);
    JsonNode dependency = c.get(RULES + "/" + third);
    assertThat(dependency.required("dependentId").asLong()).isEqualTo(b);
    assertThat(dependency.at("/requiredIds/0").asLong()).isEqualTo(a);
    JsonNode beyond = c.get(query + "&page=2&pageSize=1");
    assertThat(beyond.required("items")).isEmpty();
    assertThat(beyond.required("total").asInt()).isOne();
    for (String mismatch : List.of(query.replace("UR", "RP"), query.replace("ACTIVE", "DISABLED"),
        query.replace("CARDINALITY", "MUTEX"), query.replace("cOuRsE", "x".repeat(128)))) {
      assertThat(c.get(mismatch).required("total").asInt()).isZero();
    }
    for (String invalid : List.of("keyword=", "keyword=" + "x".repeat(129), "status=unknown",
        "targetType=unknown", "kind=unknown", "page=0", "pageSize=0", "pageSize=101")) {
      c.reject("GET", RULES + "?" + invalid, null, 400);
    }
  }

  @Test
  @DisplayName("BE-R10-22 编辑替换原边，停用规则仍须拒绝自依赖、循环以及不存在的成员")
  default void replaceDisabledDependency() throws Exception {
    MvcContract c = client();
    long a = c.newRole("甲");
    long b = c.newRole("乙");
    long d = c.newRole("丙");
    String path = RULES + "/" + c.create(RULES, requires("UR", a, b));
    c.create(RULES, requires("UR", b, d));
    c.status(path, "DISABLED");
    JsonNode saved = c.get(path);
    c.reject("PUT", path, requires("UR", d, b), 409);
    assertThat(c.get(path)).isEqualTo(saved);
    c.reject("PUT", path, requires("UR", a, a), 409);
    assertThat(c.get(path)).isEqualTo(saved);
    c.reject("PUT", path, requires("UR", a, Long.MAX_VALUE), 404);
    assertThat(c.get(path)).isEqualTo(saved);
    c.put(path, requires("UR", b, a));
    JsonNode replaced = c.get(path);
    assertThat(replaced.required("id")).isEqualTo(saved.required("id"));
    assertThat(replaced.required("status").asText()).isEqualTo("DISABLED");
    assertThat(replaced.required("dependentId").asLong()).isEqualTo(b);
    assertThat(replaced.at("/requiredIds/0").asLong()).isEqualTo(a);
  }

  @Test
  @DisplayName("BE-R10-23 基数、互斥和共现各自校验必填字段与成员列表，失败后原规则不变")
  default void ruleShapeAndMembers() throws Exception {
    MvcContract c = client();
    long a = c.newRole("甲");
    long b = c.newRole("乙");
    String path = RULES + "/" + c.create(RULES, limit("UR", a, 2));
    c.status(path, "DISABLED");
    JsonNode saved = c.get(path);
    for (Map<String, Object> valid : List.of(limit("UR", a, 1), mutex("UR", a, b), requires("UR", a, b))) {
      for (String key : valid.keySet()) {
        Map<String, Object> input = new HashMap<>(valid);
        input.remove(key);
        c.reject("PUT", path, input, 400);
        assertThat(c.get(path)).isEqualTo(saved);
      }
    }
    for (String key : List.of("memberIds", "requiredIds")) {
      Map<String, Object> input = new HashMap<>(key.equals("memberIds") ? mutex("UR", a, b) : requires("UR", a, b));
      for (List<Long> ids : List.of(List.of(b, b), Arrays.asList(b, null), List.of(b, 0L), List.of(b, -1L))) {
        input.put(key, ids);
        c.reject("PUT", path, input, 400);
        assertThat(c.get(path)).isEqualTo(saved);
      }
    }
    for (Map<String, Object> invalid : List.of(limit("UR", 0, 1), limit("XX", a, 1),
        requires("UR", 0, b), mutex("RP"), requires("RP", 1))) {
      c.reject("POST", RULES, invalid, 400);
    }
    assertThat(c.get(RULES).required("total").asInt()).isOne();
  }

  @Test
  @DisplayName("BE-R10-24 跨应用权限可以互斥，约束按单个角色判断，两个父角色分别提供互斥权限时拒绝")
  default void mutexWithinOneRole() throws Exception {
    MvcContract c = client();
    long p = c.create(APPS + "/" + c.application("one") + "/permissions", permission("view", "BUTTON", null));
    long q = c.create(APPS + "/" + c.application("two") + "/permissions", permission("view", "BUTTON", null));
    long a = c.newRole("权限甲", p);
    long b = c.newRole("权限乙", q);
    long rule = c.create(RULES, mutex("RP", p, q));
    long user = c.create(USERS, registration("both", 1));
    c.assign(user, a, b);
    assertThat(c.get(USERS + "/" + user).required("roleIds")).hasSize(2);
    String child = ROLES + "/" + c.create(ROLES, role("下级", List.of(a), List.of()));
    JsonNode saved = c.get(child);
    violation(c.reject("PUT", child, role("下级", List.of(a, b), List.of()), 409), rule);
    assertThat(c.get(child)).isEqualTo(saved);
    c.status(RULES + "/" + rule, "DISABLED");
    c.put(child, role("下级", List.of(a, b), List.of()));
    assertThat(c.get(child).required("parentRoleIds")).hasSize(2);
  }

  @Test
  @DisplayName("BE-R10-25 跨应用前置权限失效时回滚应用或权限停用，其他角色的授权不能补足")
  default void crossApplicationPrerequisite() throws Exception {
    MvcContract c = client();
    String base = APPS + "/" + c.application("provider");
    long p = c.create(base + "/permissions", permission("read", "BUTTON", null));
    long q = c.create(APPS + "/" + c.application("consumer") + "/permissions",
        permission("edit", "BUTTON", null));
    long rule = c.create(RULES, requires("RP", q, p));
    long other = c.newRole("查看", p);
    long owner = c.newRole("编辑", p, q);
    long user = c.create(USERS, registration("course", 1));
    c.assign(user, other, owner);
    String role = ROLES + "/" + owner;
    JsonNode saved = c.get(role);
    violation(c.reject("PUT", role, role("编辑", List.of(), List.of(q)), 409), rule);
    for (String item : List.of(base, base + "/permissions/" + p)) {
      violation(c.reject("PATCH", item + "/status", Map.of("status", "DISABLED"), 409), rule);
      assertThat(c.get(item).required("status").asText()).isEqualTo("ACTIVE");
      assertThat(c.get(role)).isEqualTo(saved);
    }
    c.put(role, role("编辑", List.of(other), List.of(q)));
    assertThat(c.get(role).at("/parentRoleIds/0").asLong()).isEqualTo(other);
  }

  /** 先确认原规则限制用户人数，改为权限互斥后，从用户分配和角色配置两端验证规则已替换。 */
  @Test
  @DisplayName("BE-R10-26 启用中的角色基数改为权限互斥，编号和状态保留，旧名额限制解除")
  default void replaceRuleTargetAndKind() throws Exception {
    MvcContract c = client();
    String permissions = APPS + "/" + c.application("review") + "/permissions";
    long submit = c.create(permissions, permission("submit", "BUTTON", null));
    long check = c.create(permissions, permission("check", "BUTTON", null));
    long role = c.newRole("提交人", submit);
    long user = c.create(USERS, registration("writer", 1));
    long rule = c.create(RULES, limit("UR", role, 0));
    String path = RULES + "/" + rule;
    violation(c.reject("PUT", USERS + "/" + user + "/roles", Map.of("roleIds", List.of(role)), 409), rule);
    c.put(path, mutex("RP", submit, check));
    JsonNode changed = c.get(path);
    assertThat(changed.required("id").asLong()).isEqualTo(rule);
    assertThat(changed.required("status").asText()).isEqualTo("ACTIVE");
    assertThat(changed.required("name").asText()).isEqualTo("互斥");
    assertThat(changed.required("targetType").asText()).isEqualTo("RP");
    assertThat(changed.required("kind").asText()).isEqualTo("MUTEX");
    assertThat(changed.required("memberIds")).extracting(JsonNode::asLong).containsExactlyInAnyOrder(submit, check);
    for (String old : List.of("memberId", "maxCount", "usage")) {
      assertThat(changed.has(old)).isFalse();
    }
    c.assign(user, role);
    assertThat(c.get(USERS + "/" + user).at("/roleIds/0").asLong()).isEqualTo(role);
    String target = ROLES + "/" + role;
    violation(c.reject("PUT", target, role("提交人", List.of(), List.of(submit, check)), 409), rule);
    assertThat(c.get(target).required("permissionIds")).extracting(JsonNode::asLong).containsExactly(submit);
  }

  /** 同一管理者先设置规则，再分配角色。前者只展示范围内的冲突人，后者不返回人员名单。 */
  @Test
  @DisplayName("BE-R10-27 新增互斥规则统计两名冲突用户但仅列可见者，解除冲突建规则后重新授权不列名单")
  default void scopedMutexConflicts() throws Exception {
    MvcContract c = client();
    long branch = c.department("学院", 1);
    long manager = c.create(USERS, registration("manager", branch));
    c.assign(manager, 1L);
    String token = c.login("manager", CENTER);
    long first = c.newRole("出题");
    long second = c.newRole("应试");
    Map<String, Object> local = registration("inside", branch);
    local.put("name", "院内成员");
    Map<String, Object> distant = registration("outside", 1);
    distant.put("name", "院外成员");
    long inside = c.create(USERS, local);
    long outside = c.create(USERS, distant);
    c.assign(inside, first, second);
    c.assign(outside, first, second);
    Map<String, Object> input = mutex("UR", first, second);
    JsonNode error = c.call(token, "POST", RULES, input, 409);
    JsonNode conflicts = error.at("/violations/0").required("conflicts");
    assertThat(conflicts.required("count").asInt()).isEqualTo(2);
    assertThat(conflicts.required("holders")).extracting(h -> h.required("id").asLong()).containsExactly(inside);
    assertThat(conflicts.at("/holders/0/name").asText()).isEqualTo("院内成员");
    assertThat(error.toString()).doesNotContain("院外成员", "outside");
    assertThat(c.get(RULES).required("total").asInt()).isZero();
    c.assign(inside, first);
    c.assign(outside, second);
    long rule = c.call(token, "POST", RULES, input, 201).required("id").asLong();
    String target = USERS + "/" + inside;
    JsonNode rejected = c.call(token, "PUT", target + "/roles", Map.of("roleIds", List.of(first, second)), 409);
    violation(rejected, rule);
    JsonNode item = rejected.at("/violations/0");
    assertThat(item.required("ruleName").asText()).isEqualTo("互斥");
    assertThat(item.required("reason").asText()).contains("出题", "应试");
    assertThat(item.has("conflicts")).isFalse();
    assertThat(rejected.toString()).doesNotContain("院内成员", "院外成员");
    assertThat(c.get(target).required("roleIds")).extracting(JsonNode::asLong).containsExactly(first);
  }

  /** 只调整已分配角色的继承边，用户原有的直接角色不变，也可能引入互斥。 */
  @Test
  @DisplayName("BE-R10-28 新增父角色使用户同时持有互斥角色时拒绝，保留原继承关系和用户分配")
  default void inheritedUserMutex() throws Exception {
    MvcContract c = client();
    long reviewer = c.newRole("评审");
    long applicant = c.newRole("申请");
    long member = c.newRole("成员");
    long child = c.create(ROLES, role("组长", List.of(member), List.of()));
    long user = c.create(USERS, registration("leader", 1));
    c.assign(user, child, applicant);
    long rule = c.create(RULES, mutex("UR", reviewer, applicant));
    String path = ROLES + "/" + child;
    String account = USERS + "/" + user;
    JsonNode original = c.get(path);
    JsonNode grants = c.get(account + "/authorization");
    Map<String, Object> change = role("组长", List.of(member, reviewer), List.of());
    violation(c.reject("PUT", path, change, 409), rule);
    assertThat(c.get(path)).isEqualTo(original);
    assertThat(c.get(account).required("roleIds")).extracting(JsonNode::asLong)
        .containsExactlyInAnyOrder(child, applicant);
    assertThat(c.get(account + "/authorization")).isEqualTo(grants);
    c.assign(user, child);
    c.put(path, change);
    assertThat(c.get(path).required("parentRoleIds")).extracting(JsonNode::asLong)
        .containsExactlyInAnyOrder(member, reviewer);
  }

  /** 范围外的占用者始终保留。逐条撤销范围内用户的两条路径，核对名额和可见名单。 */
  @Test
  @DisplayName("BE-R10-29 基数详情按全局用户去重，撤销最后一条有效路径才释放名额，范围外持有者不列名")
  default void scopedUsageAfterRevocation() throws Exception {
    MvcContract c = client();
    long branch = c.department("学院", 1);
    long manager = c.create(USERS, registration("manager", branch));
    c.assign(manager, 1L);
    String token = c.login("manager", CENTER);
    long parent = c.newRole("查阅");
    long child = c.create(ROLES, role("编辑", List.of(parent), List.of()));
    long visible = c.create(USERS, registration("inside", c.department("系", branch)));
    long hidden = c.create(USERS, registration("outside", 1));
    c.assign(visible, parent, child);
    c.assign(hidden, parent);
    String path = RULES + "/" + c.create(RULES, limit("UR", parent, 2));
    JsonNode usage = c.call(token, "GET", path, null, 200).required("usage");
    assertThat(usage.required("count").asInt()).isEqualTo(2);
    assertThat(usage.required("holders")).extracting(h -> h.required("id").asLong()).containsExactly(visible);
    c.assign(visible, child);
    assertThat(c.call(token, "GET", path, null, 200).required("usage")).isEqualTo(usage);
    c.assign(visible);
    JsonNode remaining = c.call(token, "GET", path, null, 200).required("usage");
    assertThat(remaining.required("count").asInt()).isOne();
    assertThat(remaining.required("holders")).isEmpty();
    assertThat(c.get(path).at("/usage/holders/0/id").asLong()).isEqualTo(hidden);
  }
}
