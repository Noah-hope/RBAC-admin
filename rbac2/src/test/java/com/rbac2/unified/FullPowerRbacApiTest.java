package com.rbac2.unified;

import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.TestPropertySource;

/** 使用仅激活 FullPower 的应用复跑共享 HTTP 契约。 */
@ActiveProfiles(profiles = "fullpower", inheritProfiles = false)
@TestPropertySource(properties = "spring.datasource.url=jdbc:h2:mem:fp-http;MODE=MySQL;DB_CLOSE_DELAY=-1")
class FullPowerRbacApiTest extends RbacApiTest {}
