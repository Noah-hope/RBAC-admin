package com.rbac2.unified.acceptance.app;

import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.TestPropertySource;

/** 在独立 FullPower Profile 重跑应用、权限和接口管理验收。 */
@ActiveProfiles(profiles = "fullpower", inheritProfiles = false)
@TestPropertySource(properties = "spring.datasource.url=jdbc:h2:mem:fp-standalone-app;MODE=MySQL;DB_CLOSE_DELAY=-1")
class StandaloneFullPowerApplicationApiTest extends ApplicationApiTest {}
