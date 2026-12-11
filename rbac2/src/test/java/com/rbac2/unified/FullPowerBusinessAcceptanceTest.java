package com.rbac2.unified;

import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.TestPropertySource;

/** 以 FullPower 单独重跑授权、约束、审批、生命周期、审计和 WebFlux 读取的既有用例。 */
@ActiveProfiles(profiles = "fullpower", inheritProfiles = false)
@TestPropertySource(properties = "spring.datasource.url=jdbc:h2:mem:fp-standalone-business;MODE=MySQL;DB_CLOSE_DELAY=-1")
class FullPowerBusinessAcceptanceTest extends Rbac2DddTest {}
