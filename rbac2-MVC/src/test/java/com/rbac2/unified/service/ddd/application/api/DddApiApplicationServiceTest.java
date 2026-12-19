package com.rbac2.unified.service.ddd.application.api;

import com.rbac2.unified.infrastructure.persistence.adapter.ddd.JpaApiRepositoryAdapter;
import com.rbac2.unified.infrastructure.persistence.adapter.ddd.JpaBusinessApplicationRepositoryAdapter;
import com.rbac2.unified.infrastructure.persistence.adapter.ddd.JpaPermissionRepositoryAdapter;
import com.rbac2.unified.infrastructure.persistence.gateway.ddd.JpaPermissionCatalogGateway;
import com.rbac2.unified.service.port.api.ApiUseCaseContract;
import org.springframework.context.annotation.Import;
import org.springframework.test.context.TestPropertySource;

/** 使用 DDD 领域仓储验证接口用例。 */
@TestPropertySource(properties = {
    "app.backend-strategy=ddd",
    "spring.datasource.url=jdbc:h2:mem:dddApis;MODE=MySQL"
})
@Import({
    DddApiApplicationService.class,
    JpaPermissionCatalogGateway.class,
    JpaApiRepositoryAdapter.class,
    JpaBusinessApplicationRepositoryAdapter.class,
    JpaPermissionRepositoryAdapter.class
})
class DddApiApplicationServiceTest extends ApiUseCaseContract {
}
