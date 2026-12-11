package com.rbac2.unified;

import com.rbac2.unified.service.port.lifecycle.ResourceLifecycleUseCase;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.context.bean.override.mockito.MockitoSpyBean;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** 验证 FullPower 资源删除及角色启停。 */
@ActiveProfiles(profiles = {"structured", "fullpower"}, inheritProfiles = false)
@TestPropertySource(properties = {
    "spring.datasource.url=jdbc:h2:mem:fp-lifecycle;MODE=MySQL;DB_CLOSE_DELAY=-1",
    "rbac.constraint.fullpower.enabled=true"
})
class FullPowerLifecycleTest extends Rbac2StructuredTest {
  @MockitoSpyBean(name = "structuredResourceLifecycleService")
  private ResourceLifecycleUseCase previousLifecycle;

  /** 应用仍有关联时拒绝删除，无引用时清理目录。 */
  @Override
  @Test
  void deletesUnusedApplicationCatalog() throws Exception {
    super.deletesUnusedApplicationCatalog();
    verifyNoInteractions(previousLifecycle);
  }

  /** 停用前置角色违反共现约束时，保留原状态和授权。 */
  @Test
  void refusesToDisablePrerequisite() throws Exception {
    String admin = login("admin", CENTER);
    long department = department(admin, "角色启停共现");
    long user = user(admin, department, "fp-status-role-user");
    long prerequisite = role(admin, "启停前置", List.of(), List.of());
    long dependent = role(admin, "启停依赖", List.of(), List.of());
    mvc.perform(body(put(USER_ROLES, user), admin, Map.of("roleIds", List.of(prerequisite, dependent))))
        .andExpect(status().isOk());
    long rule = create(admin, RULES, cooccurrence("启停共现", "USER_ROLE", "ACTIVE", dependent, List.of(prerequisite)));
    try {
      mvc.perform(body(patch(ROLES + "/{id}", prerequisite), admin, Map.of("status", "DISABLED")))
          .andExpect(status().isConflict())
          .andExpect(jsonPath("$.violations[0].missingPrerequisiteMemberIds[0]").value(prerequisite));
      mvc.perform(auth(get(ROLES + "/{id}", prerequisite), admin)).andExpect(status().isOk())
          .andExpect(jsonPath("$.status").value("ACTIVE"));
      verifyNoInteractions(previousLifecycle);
    } finally {
      mvc.perform(auth(delete(RULE, rule), admin)).andExpect(status().isNoContent());
    }
  }

  /** 删除无业务关联的用户后，组织用户详情不可读取。 */
  @Test
  void removesUnassignedUserFromOrganization() throws Exception {
    String admin = login("admin", CENTER);
    long department = department(admin, "退出组织验收");
    long user = user(admin, department, "fp-user-removal");
    mvc.perform(auth(delete(USERS + "/{id}", user), admin)).andExpect(status().isNoContent());
    mvc.perform(auth(get(USERS + "/{id}", user), admin)).andExpect(status().isNotFound());
    verifyNoInteractions(previousLifecycle);
  }

  /** 存量按钮阻止删除所属菜单，清理后可删除菜单。 */
  @Test
  void requiresRemovingButtonBeforeMenu() throws Exception {
    String admin = login("admin", CENTER);
    long app = create(admin, APPS, Map.of("name", "权限退出验收", "code", "fp-permission-removal"));
    String catalog = APPS + "/" + app + "/permissions";
    long menu = create(admin, catalog, Map.of("name", "菜单", "code", "remove:menu", "type", "MENU"));
    long button = create(admin, catalog, Map.of("name", "按钮", "code", "remove:button", "type", "BUTTON", "parentId", menu));
    mvc.perform(auth(delete(catalog + "/{id}", menu), admin)).andExpect(status().isConflict());
    mvc.perform(auth(delete(catalog + "/{id}", button), admin)).andExpect(status().isNoContent());
    mvc.perform(auth(delete(catalog + "/{id}", menu), admin)).andExpect(status().isNoContent());
    verifyNoInteractions(previousLifecycle);
  }
}
