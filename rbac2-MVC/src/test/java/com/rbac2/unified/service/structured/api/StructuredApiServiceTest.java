package com.rbac2.unified.service.structured.api;

import com.rbac2.unified.service.port.api.ApiUseCaseContract;
import org.springframework.context.annotation.Import;
import org.springframework.test.context.TestPropertySource;

/** 使用结构化服务验证接口用例。 */
@TestPropertySource(properties = "spring.datasource.url=jdbc:h2:mem:structuredApis;MODE=MySQL")
@Import(StructuredApiService.class)
class StructuredApiServiceTest extends ApiUseCaseContract {
}
