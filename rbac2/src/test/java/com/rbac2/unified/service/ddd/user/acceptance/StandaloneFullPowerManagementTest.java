package com.rbac2.unified.service.ddd.user.acceptance;

import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.TestPropertySource;

/** 在独立 FullPower Profile 重跑应用、权限和接口管理验收。 */
@ActiveProfiles(profiles = "fullpower", inheritProfiles = false)
@TestPropertySource(properties = "spring.datasource.url=jdbc:h2:mem:fp-standalone-app;MODE=MySQL;DB_CLOSE_DELAY=-1")
class StandaloneFullPowerApplicationApiTest extends ApplicationApiTest {}

/** 在独立 FullPower Profile 重跑部门与用户管理验收。 */
@ActiveProfiles(profiles = "fullpower", inheritProfiles = false)
@TestPropertySource(properties = "spring.datasource.url=jdbc:h2:mem:fp-standalone-users;MODE=MySQL;DB_CLOSE_DELAY=-1")
class StandaloneFullPowerDepartmentUserApiTest extends DepartmentUserApiTest {}
