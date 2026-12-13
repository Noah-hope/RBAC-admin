package com.rbac2.unified;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** 两种原有实现与 FullPower 共用的共现配置验收和 HTTP 测试环境。 */
@ActiveProfiles("structured")
@SpringBootTest(properties = {
    "spring.datasource.url=jdbc:h2:mem:rbac2-structured;MODE=MySQL;DB_CLOSE_DELAY=-1",
    "spring.datasource.username=sa", "spring.datasource.password=",
    "spring.jpa.hibernate.ddl-auto=create-drop", "spring.flyway.enabled=false",
    "spring.jpa.defer-datasource-initialization=true", "spring.sql.init.mode=always",
    "spring.sql.init.data-locations=classpath:test-bootstrap.sql",
    "rbac.bootstrap.username=admin", "rbac.bootstrap.password=demo1234",
    "rbac.data-protection.key=AAECAwQFBgcICQoLDA0ODxAREhMUFRYXGBkaGxwdHh8="
})
@AutoConfigureMockMvc
abstract class Rbac2CooccurrenceContract {

  static final String LOGIN = "/auth/login";
  static final String USERS = "/api/v1/users";
  static final String USER = USERS + "/{id}";
  static final String USER_ROLES = USER + "/roles";
  static final String ROLES = "/api/v1/roles";
  static final String APPS = "/api/v1/applications";
  static final String RULES = "/api/v1/constraints";
  static final String RULE = RULES + "/{id}";
  static final String DEPARTMENTS = "/api/v1/departments";
  static final String CENTER = "permission-center";
  static final String PASSWORD = "demo1234";

  @Autowired
  MockMvc mvc;

  @Autowired
  ObjectMapper json;

  /** 为共用 HTTP 验收配置测试签名密钥。 */
  @DynamicPropertySource
  static void signingKeys(DynamicPropertyRegistry properties) throws Exception {
    RbacApiTest.signingKeys(properties);
  }

  /** 严格方向贯穿列表、详情与编辑，配置图包含停用规则。 */
  @Test
  @DisplayName("T22 共现拒绝环和自依赖，列表、详情保留独立的依赖项和前置项")
  void configuresDirectionalCooccurrence() throws Exception {
    String admin = login("admin", CENTER);
    long first = role(admin, "配置角色甲", List.of(), List.of());
    long second = role(admin, "配置角色乙", List.of(), List.of());
    long third = role(admin, "配置角色丙", List.of(), List.of());
    long fourth = role(admin, "配置角色丁", List.of(), List.of());
    mvc.perform(body(post(RULES), admin,
            cooccurrence("自依赖", "USER_ROLE", "DISABLED", first, List.of(first))))
        .andExpect(status().isBadRequest());
    mvc.perform(body(post(RULES), admin,
            cooccurrence("前置项重复", "USER_ROLE", "DISABLED", first, List.of(second, second))))
        .andExpect(status().isBadRequest());
    long rule = create(admin, RULES, cooccurrence("配置规则甲", "USER_ROLE", "DISABLED",
        first, List.of(second, third)));
    long next = create(admin, RULES, cooccurrence("配置规则乙", "USER_ROLE", "DISABLED",
        second, List.of(fourth)));
    try {
      mvc.perform(auth(get(RULES).param("type", "CO_OCCURRENCE"), admin))
          .andExpect(status().isOk())
          .andExpect(jsonPath("$.items[0].dependentMember.id").value(first))
          .andExpect(jsonPath("$.items[0].prerequisiteMembers.length()").value(2));
      mvc.perform(body(post(RULES), admin,
              cooccurrence("传递成环", "USER_ROLE", "DISABLED", fourth, List.of(first))))
          .andExpect(status().isBadRequest());
      long department = department(admin, "共现依赖链部门");
      long user = user(admin, department, "rbac2-cooccur-chain");
      mvc.perform(body(put(USER_ROLES, user), admin, Map.of("roleIds", List.of(first, second, third))))
          .andExpect(status().isOk());
      mvc.perform(body(patch(RULE, rule), admin, Map.of("status", "ACTIVE"))).andExpect(status().isOk());
      mvc.perform(body(patch(RULE, next), admin, Map.of("status", "ACTIVE")))
          .andExpect(status().isConflict())
          .andExpect(jsonPath("$.violations[0].missingPrerequisiteMemberIds[0]").value(fourth));
      mvc.perform(auth(get(RULE, next), admin)).andExpect(status().isOk())
          .andExpect(jsonPath("$.status").value("DISABLED"));
      mvc.perform(body(put(USER_ROLES, user), admin, Map.of("roleIds", List.of(first, second, third, fourth))))
          .andExpect(status().isOk());
      mvc.perform(body(patch(RULE, next), admin, Map.of("status", "ACTIVE"))).andExpect(status().isOk());
      mvc.perform(body(put(USER_ROLES, user), admin, Map.of("roleIds", List.of(first, second, third))))
          .andExpect(status().isConflict())
          .andExpect(jsonPath("$.violations[0].missingPrerequisiteMemberIds[0]").value(fourth));
      mvc.perform(body(put(RULE, rule), admin,
              cooccurrence("替换同一规则", "USER_ROLE", "DISABLED", third, List.of(first, second))))
          .andExpect(status().isOk()).andExpect(jsonPath("$.dependentMember.id").value(third));
      mvc.perform(auth(get(RULE, rule), admin)).andExpect(status().isOk())
          .andExpect(jsonPath("$.dependentMember.id").value(third))
          .andExpect(jsonPath("$.prerequisiteMembers.length()").value(2))
          .andExpect(jsonPath("$.members").doesNotExist());
    } finally {
      mvc.perform(auth(delete(RULE, next), admin)).andExpect(status().isNoContent());
      mvc.perform(auth(delete(RULE, rule), admin)).andExpect(status().isNoContent());
    }
  }

  /** 存量角色的继承权限计入启用检查，拒绝时保留原状态。 */
  @Test
  @DisplayName("T22 共现启用检查继承权限，缺项拒绝后可以补齐再启用")
  void enablesPermissionCooccurrenceWithInheritedPrerequisites() throws Exception {
    String admin = login("admin", CENTER);
    long app = create(admin, APPS, Map.of("name", "共现启用验收应用", "code", "cooccurrence-enable"));
    String catalog = APPS + "/" + app + "/permissions";
    long first = create(admin, catalog, Map.of("name", "读取", "code", "enable:read", "type", "MENU"));
    long second = create(admin, catalog, Map.of("name", "编辑", "code", "enable:edit", "type", "MENU"));
    long dependent = create(admin, catalog, Map.of("name", "发布", "code", "enable:publish", "type", "MENU"));
    long parent = role(admin, "启用验收前置权限", List.of(first), List.of());
    long child = role(admin, "启用验收依赖权限", List.of(dependent), List.of(parent));
    List<Long> prerequisites = List.of(first, second);

    mvc.perform(body(post(RULES), admin,
            cooccurrence("不完整权限共现", "ROLE_PERMISSION", "ACTIVE", dependent, prerequisites)))
        .andExpect(status().isConflict())
        .andExpect(jsonPath("$.violations[0].constraintId").doesNotExist())
        .andExpect(jsonPath("$.violations[0].missingPrerequisiteMemberIds[0]").value(second));
    long rule = create(admin, RULES,
        cooccurrence("继承权限共现", "ROLE_PERMISSION", "DISABLED", dependent, prerequisites));
    try {
      mvc.perform(auth(get(RULE, rule), admin)).andExpect(status().isOk())
          .andExpect(jsonPath("$.dependentMember.applicationId").value(app))
          .andExpect(jsonPath("$.prerequisiteMembers.length()").value(2));
      mvc.perform(body(patch(RULE, rule), admin, Map.of("status", "ACTIVE")))
          .andExpect(status().isConflict())
          .andExpect(jsonPath("$.violations[0].subjects[0].id").value(child))
          .andExpect(jsonPath("$.violations[0].missingPrerequisiteMemberIds[0]").value(second));
      mvc.perform(auth(get(RULE, rule), admin)).andExpect(status().isOk())
          .andExpect(jsonPath("$.status").value("DISABLED"));
      mvc.perform(body(put(ROLES + "/{id}", parent), admin,
              roleInput("启用验收前置权限", prerequisites, List.of())))
          .andExpect(status().isOk());
      mvc.perform(body(patch(RULE, rule), admin, Map.of("status", "ACTIVE")))
          .andExpect(status().isOk()).andExpect(jsonPath("$.status").value("ACTIVE"));
    } finally {
      mvc.perform(auth(delete(RULE, rule), admin)).andExpect(status().isNoContent());
    }
  }

  /** 两种授权关系使用相同的共现配置契约。 */
  Map<String, Object> cooccurrence(String name, String relation, String ruleStatus, long dependent,
      List<Long> prerequisites) {
    return Map.of("name", name, "type", "CO_OCCURRENCE", "relation", relation, "status", ruleStatus,
        "dependentMemberId", dependent, "prerequisiteMemberIds", prerequisites);
  }

  long department(String token, String name) throws Exception {
    return create(token, DEPARTMENTS, json.createObjectNode().put("name", name).putNull("parentId"));
  }

  long user(String admin, long department, String username) throws Exception {
    return create(admin, USERS, Map.of("username", username, "name", username, "initialPassword", PASSWORD,
        "departmentId", department));
  }

  long role(String admin, String name, List<Long> permissions, List<Long> parents) throws Exception {
    return create(admin, ROLES, roleInput(name, permissions, parents));
  }

  Map<String, Object> roleInput(String name, List<Long> permissions, List<Long> parents) {
    return Map.of("name", name, "description", "", "permissionIds", permissions, "inheritedRoleIds", parents);
  }

  String login(String username, String system) throws Exception {
    MvcResult result = mvc.perform(body(post(LOGIN), null,
            Map.of("username", username, "password", PASSWORD, "systems", List.of(system))))
        .andExpect(status().isOk()).andReturn();
    return response(result).path("accessToken").asText();
  }

  long create(String token, String path, Object payload) throws Exception {
    MvcResult result = mvc.perform(body(post(path), token, payload)).andExpect(status().isCreated()).andReturn();
    JsonNode data = response(result);
    return (USERS.equals(path) ? data.path("user") : data).path("id").longValue();
  }

  JsonNode response(MvcResult result) throws Exception {
    return json.readTree(result.getResponse().getContentAsByteArray());
  }

  MockHttpServletRequestBuilder body(MockHttpServletRequestBuilder request, String token,
      Object value) throws Exception {
    return auth(request, token).contentType(MediaType.APPLICATION_JSON).content(json.writeValueAsBytes(value));
  }

  MockHttpServletRequestBuilder auth(MockHttpServletRequestBuilder request, String token) {
    return token == null ? request : request.header("Authorization", "Bearer " + token);
  }
}
