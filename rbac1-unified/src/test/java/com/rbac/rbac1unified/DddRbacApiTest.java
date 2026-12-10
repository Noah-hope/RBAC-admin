package com.rbac.rbac1unified;

import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.TestPropertySource;

/** 在独立的 H2 数据库上，用 DDD 实现运行同一套 HTTP 验收用例。 */
@ActiveProfiles(profiles = "ddd", inheritProfiles = false)
@TestPropertySource(properties = "spring.datasource.url=jdbc:h2:mem:http-ddd;MODE=MySQL;DB_CLOSE_DELAY=-1")
class DddRbacApiTest extends RbacApiTest {}
