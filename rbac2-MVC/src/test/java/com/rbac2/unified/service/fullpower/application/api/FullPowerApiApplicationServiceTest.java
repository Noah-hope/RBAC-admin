package com.rbac2.unified.service.fullpower.application.api;

import com.rbac2.unified.infrastructure.persistence.adapter.fullpower.JpaApiRepositoryAdapter;
import com.rbac2.unified.infrastructure.persistence.adapter.fullpower.JpaBusinessApplicationRepositoryAdapter;
import com.rbac2.unified.infrastructure.persistence.adapter.fullpower.JpaPermissionRepositoryAdapter;
import com.rbac2.unified.infrastructure.persistence.gateway.fullpower.JpaPermissionCatalogGateway;
import com.rbac2.unified.service.fullpower.domain.collaboration.ApiDependencies;
import com.rbac2.unified.service.port.api.ApiUseCaseContract;
import org.springframework.context.annotation.Import;
import org.springframework.test.context.TestPropertySource;

/** 使用 FullPower 领域仓储验证接口用例。 */
@TestPropertySource(properties = {
    "app.backend-strategy=fullpower",
    "spring.datasource.url=jdbc:h2:mem:fullpowerApis;MODE=MySQL"
})
@Import({
    FullPowerApiApplicationService.class,
    ApiCatalogService.class,
    ApiDependencies.class,
    JpaPermissionCatalogGateway.class,
    JpaApiRepositoryAdapter.class,
    JpaBusinessApplicationRepositoryAdapter.class,
    JpaPermissionRepositoryAdapter.class
})
class FullPowerApiApplicationServiceTest extends ApiUseCaseContract {
}
