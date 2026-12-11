package com.rbac2.unified.service.ddd.user.acceptance;

import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.TestPropertySource;

/** 复用申请目录、撤回、审核、继承和部门范围的完整验收契约。 */
@ActiveProfiles(profiles = {"ddd", "fullpower"}, inheritProfiles = false)
@TestPropertySource(properties = "spring.datasource.url=jdbc:h2:mem:fp-requests;MODE=MySQL;DB_CLOSE_DELAY=-1")
class FullPowerRequestApiTest extends RequestApiTest {}
