package com.rbac2.unified.service.structured.integration;

import com.rbac2.unified.service.port.ServiceFlowContract;
import org.springframework.test.context.TestPropertySource;

/** 验证 structured 策略下的用例协作。 */
@TestPropertySource(properties = {
    "spring.datasource.url=jdbc:h2:mem:structuredFlow;MODE=MySQL"
})
class StructuredFlowTest extends ServiceFlowContract {
}
