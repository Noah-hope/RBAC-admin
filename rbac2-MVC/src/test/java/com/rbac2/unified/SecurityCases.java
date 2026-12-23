package com.rbac2.unified;

import static com.rbac2.unified.MvcContract.*;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.*;

import com.rbac2.unified.infrastructure.logging.OperationLogDocument;
import com.rbac2.unified.service.port.audit.query.ListAuditLogsQuery;
import com.rbac2.unified.service.port.common.PageResult;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicReference;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;

interface SecurityCases extends ContractFixture {
  @Test
  @DisplayName("BE-R11-01 BCrypt 凭据及加密资料可正确还原")
  default void protectedFields() throws Exception {
    var c = client();
    long id = c.create(USERS, registration("secured", 1));
    var row = c.db.queryForMap("select password_hash,name_ciphertext,phone_ciphertext from sys_user where id=?", id);
    var hash = (String) row.get("password_hash");
    var passwords = new BCryptPasswordEncoder();
    assertThat(passwords.matches(PASSWORD, hash)).isTrue();
    assertThat(passwords.matches("different", hash)).isFalse();
    var user = c.get(USERS + "/" + id);
    for (String field : List.of("name", "phone")) {
      String plain = user.required(field).asText();
      assertThat(plain).isEqualTo(field.equals("name") ? "测试用户" : "13500000000");
      byte[] bytes = (byte[]) row.get(field + "_ciphertext");
      assertThat(new String(bytes, StandardCharsets.UTF_8)).doesNotContain(plain);
      assertThat(c.protection.decrypt(bytes)).isEqualTo(plain);
    }
    assertThat(user.has("passwordHash") || user.has("initialPassword")).isFalse();
  }

  @Test
  @DisplayName("BE-R11-02 三类持久化数据均须与各自签名一致")
  default void integrity() throws Exception {
    var c = client();
    long id = c.create(USERS, registration("protected", 1));
    long role = c.newRole("读者", 1L);
    c.assign(id, role);
    var entity = c.users.findById(id).orElseThrow();
    c.protection.verify(entity.getProfileMac(), c.protection.profile(entity));
    entity.setUsername("different");
    assertThatThrownBy(() -> c.protection.verify(entity.getProfileMac(), c.protection.profile(entity)))
        .isInstanceOf(IllegalStateException.class);
    c.protection.verify(entity.getRoleSetMac(), c.protection.roles(id, List.of(role)));
    assertThatThrownBy(() -> c.protection.verify(entity.getRoleSetMac(), c.protection.roles(id, List.of())))
        .isInstanceOf(IllegalStateException.class);
    byte[] mac = c.db.queryForObject("select permission_set_mac from sys_role where id=?", byte[].class, role);
    c.protection.verify(mac, c.protection.permissions(role, List.of(1L)));
    assertThatThrownBy(() -> c.protection.verify(mac, c.protection.permissions(role, List.of(1L, 2L))))
        .isInstanceOf(IllegalStateException.class);
  }

  @Test
  @DisplayName("BE-R13-01 成功与失败均记录操作人和结果")
  default void auditOutcome() throws Exception {
    var c = client();
    clearInvocations(c.logs);
    c.department("新部门", 1);
    c.reject("DELETE", DEPS + "/1", null, 409);
    var records = ArgumentCaptor.forClass(OperationLogDocument.class);
    verify(c.logs, times(2)).insert(records.capture());
    assertThat(records.getAllValues()).extracting(OperationLogDocument::type)
        .containsExactly("createDepartment", "deleteDepartment");
    assertThat(records.getAllValues()).extracting(item -> item.result().name()).containsExactly("SUCCESS", "FAILURE");
    for (var log : records.getAllValues()) {
      assertThat(log.actor().username()).isEqualTo("admin");
      assertThat(log.source()).isEqualTo(OperationLogDocument.Source.INTERNAL);
      assertThat(log.before()).isNull();
      assertThat(log.after()).isNull();
    }
  }

  @Test
  @DisplayName("BE-R13-02、BE-R13-03、BE-R13-04 按会话记录课程日志，拒绝敏感参数及不合规摘要")
  default void auditRequest() throws Exception {
    var c = client();
    String route = "/auth/audit-logs";
    String apis = APPS + "/1/apis";
    for (String method : List.of("GET", "POST")) {
      String op = method.equals("GET") ? "listAuditLogs" : "writeAuditLog";
      c.create(apis, Map.of("operationId", op, "httpMethod", method, "path", route, "permissionIds", List.of(1)));
    }
    var body = new HashMap<String, Object>();
    body.put("requestId", "921e4833-e8e1-4386-9929-3df826cf6f78");
    body.put("type", "UPDATE");
    body.put("target", "第七课");
    body.put("objectType", "course");
    body.put("objectId", "cpm-course-7");
    body.put("context", Map.of("termId", "cpm-term-2", "courseId", "wrong"));
    clearInvocations(c.logs);
    body.put("after", Map.of("password", "forbidden"));
    c.reject("POST", route, body, 400);
    body.remove("after");
    for (String target : List.of("", " ".repeat(500), "课".repeat(501))) {
      body.put("target", target);
      var error = c.reject("POST", route, body, 400);
      assertThat(error.required("code").asText()).isEqualTo("INVALID_INPUT");
    }
    verify(c.logs, never()).insert(any());
    var saved = new AtomicReference<OperationLogDocument>();
    when(c.logs.insert(any())).thenAnswer(invocation -> {
      OperationLogDocument doc = invocation.getArgument(0);
      var entry = new OperationLogDocument(7L, doc.source(), doc.applicationId(), doc.applicationCode(),
          doc.requestId(), doc.actor(), doc.occurredAt(), doc.type(), doc.objectType(), doc.objectId(),
          doc.target(), doc.before(), doc.after(), doc.result(), doc.context());
      saved.set(entry);
      return entry;
    });
    for (int length : List.of(1, 499, 500)) {
      String target = "课".repeat(length);
      body.put("requestId", UUID.randomUUID().toString());
      body.put("target", target);
      var created = c.call(c.token, "POST", route, body, 201);
      assertThat(created.required("target").asText()).isEqualTo(target);
      assertThat(saved.get().target()).isEqualTo(target);
      assertThat(created.required("courseId").asText()).isEqualTo("cpm-course-7");
      assertThat(created.required("termId").asText()).isEqualTo("cpm-term-2");
      assertThat(created.has("classId")).isFalse();
      assertThat(created.required("applicationCode").asText()).isEqualTo(CENTER);
      assertThat(created.at("/actor/username").asText()).isEqualTo("admin");
      assertThat(saved.get().source()).isEqualTo(OperationLogDocument.Source.EXTERNAL);
    }
    verify(c.logs, times(3)).insert(any());
    when(c.logs.findExternal(eq(1L), any())).thenReturn(new PageResult<>(1, 20, 1, List.of(saved.get())));
    var page = c.get(route);
    assertThat(page.required("total").asInt()).isOne();
    assertThat(page.at("/items/0/requestId").asText()).isEqualTo(body.get("requestId"));
    c.reject("GET", route + "?pageSize=101", null, 400);
  }

  @Test
  @DisplayName("BE-R13-03、BE-R13-05 日志时间允许单侧边界，按时区偏移比较毫秒时刻")
  default void auditTimeBounds() throws Exception {
    var c = client();
    String route = "/auth/audit-logs";
    c.create(APPS + "/1/apis", Map.of("operationId", "listAuditLogs", "httpMethod", "GET",
        "path", route, "permissionIds", List.of(1)));
    String start = route + "?from=2026-01-01T00:00:00Z";
    for (String uri : List.of(start + "&to=2025-12-31T23:59:59.999Z", route + "?from=2026-01-01T00:00:00")) {
      var error = c.reject("GET", uri, null, 400);
      assertThat(error.required("code").asText()).isEqualTo("INVALID_INPUT");
    }
    verify(c.logs, never()).findExternal(any(), any());
    when(c.logs.findExternal(eq(1L), any())).thenReturn(new PageResult<>(1, 20, 0, List.of()));
    Instant at = Instant.parse("2026-01-01T00:00:00Z");
    c.get(start);
    c.get(route + "?to=2026-01-01T00:00:00Z");
    c.get(start + "&to=2025-12-31T19:00:00-05:00");
    c.get(start + "&to=2026-01-01T00:00:00.001Z");
    var queries = ArgumentCaptor.forClass(ListAuditLogsQuery.class);
    verify(c.logs, times(4)).findExternal(eq(1L), queries.capture());
    assertThat(queries.getAllValues()).containsExactly(
        new ListAuditLogsQuery(null, null, null, at, null, 1, 20),
        new ListAuditLogsQuery(null, null, null, null, at, 1, 20),
        new ListAuditLogsQuery(null, null, null, at, at, 1, 20),
        new ListAuditLogsQuery(null, null, null, at, at.plusMillis(1), 1, 20));
  }

  @Test
  @DisplayName("BE-R5-06、BE-R5a-05、BE-R5c-06、BE-R5e-02、BE-R5e-03、BE-R5i-08 管理范围同时限制读取、调入、调出和批量授权")
  default void departmentScope() throws Exception {
    var c = client();
    long a = c.department("甲", 1);
    long b = c.department("乙", 1);
    long child = c.department("丙", a);
    long manager = c.create(USERS, registration("manager", a));
    long inside = c.create(USERS, registration("inside", child));
    long outside = c.create(USERS, registration("outside", b));
    c.assign(manager, 1L);
    String session = c.login("manager", CENTER);
    String path = USERS + "/" + outside;
    for (long id : List.of(outside, 1L)) {
      c.call(session, "GET", USERS + "/" + id, null, 403);
      c.call(session, "GET", USERS + "/" + id + "/authorization", null, 403);
      c.call(session, "DELETE", USERS + "/" + id, null, 403);
      c.call(session, "PUT", USERS + "/" + id, user("modified", a), 403);
      c.call(session, "PATCH", USERS + "/" + id + "/status", Map.of("status", "DISABLED"), 403);
      c.call(session, "PUT", USERS + "/" + id + "/roles", Map.of("roleIds", List.of()), 403);
    }
    for (long unit : List.of(b, 1L)) {
      c.call(session, "GET", USERS + "?departmentId=" + unit + "&includeChildren=true", null, 403);
    }
    c.call(session, "POST", USERS, registration("illegal", b), 403);
    assertThat(c.get(USERS + "?keyword=illegal").required("total").asInt()).isZero();
    String originalHash = c.users.findById(outside).orElseThrow().getPasswordHash();
    Map<String, Object> change = user("outside", a);
    change.put("password", "rejected-change");
    c.call(session, "PUT", path, change, 403);
    assertThat(c.users.findById(outside).orElseThrow().getPasswordHash()).isEqualTo(originalHash);
    var move = user("inside", b);
    move.put("phone", "10000");
    c.call(session, "PUT", USERS + "/" + inside, move, 403);
    var current = c.get(USERS + "/" + inside);
    assertThat(current.required("departmentId").asLong()).isEqualTo(child);
    assertThat(current.required("phone").asText()).isEqualTo("13500000000");
    assertThat(c.get(path).required("departmentId").asLong()).isEqualTo(b);
    long role = c.newRole("批量");
    for (String action : List.of("GRANT", "REVOKE")) {
      if (action.equals("REVOKE")) {
        c.assign(inside, role);
        c.assign(outside, role);
      }
      var batch = Map.of("userIds", List.of(inside, outside), "roleIds", List.of(role), "action", action);
      c.call(session, "POST", API + "user-role-assignments", batch, 403);
      for (long id : List.of(inside, outside)) {
        var ids = c.get(USERS + "/" + id).required("roleIds");
        assertThat(ids).hasSize(action.equals("GRANT") ? 0 : 1);
      }
    }
  }

  @Test
  @DisplayName("BE-R5d-04 修改密码的操作日志不记录明文和摘要")
  default void passwordChangeLog() throws Exception {
    MvcContract c = client();
    long id = c.create(USERS, registration("staff", 1));
    Map<String, Object> data = user("staff", 1);
    data.put("password", "private-login-value");
    clearInvocations(c.logs);
    c.put(USERS + "/" + id, data);
    ArgumentCaptor<OperationLogDocument> record = ArgumentCaptor.forClass(OperationLogDocument.class);
    verify(c.logs).insert(record.capture());
    assertThat(record.getValue().type()).isEqualTo("updateUser");
    assertThat(c.json.writeValueAsString(record.getValue()))
        .doesNotContain("private-login-value", c.users.findById(id).orElseThrow().getPasswordHash());
  }
}
