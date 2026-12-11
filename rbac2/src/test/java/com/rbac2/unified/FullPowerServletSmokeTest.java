package com.rbac2.unified;

import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.TestPropertySource;

/** 复用真实 HTTP 冒烟场景，在独立 FullPower 下验证 MVC 与 WebFlux。 */
@ActiveProfiles(profiles = "fullpower", inheritProfiles = false)
@TestPropertySource(properties = "spring.datasource.url=jdbc:h2:mem:fp-live;MODE=MySQL;DB_CLOSE_DELAY=-1")
class FullPowerServletSmokeTest extends Rbac2DddServletSmokeTest {}
