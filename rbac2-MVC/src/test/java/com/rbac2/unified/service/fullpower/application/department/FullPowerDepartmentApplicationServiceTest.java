package com.rbac2.unified.service.fullpower.application.department;

import com.rbac2.unified.infrastructure.persistence.adapter.fullpower.JpaDepartmentRepositoryAdapter;
import com.rbac2.unified.infrastructure.persistence.gateway.fullpower.JpaDepartmentUsageGateway;
import com.rbac2.unified.service.fullpower.domain.collaboration.DepartmentDependencies;
import com.rbac2.unified.service.port.department.DepartmentUseCaseContract;
import org.springframework.context.annotation.Import;
import org.springframework.test.context.TestPropertySource;

/** 通过 FullPower 仓储适配器验证部门应用服务。 */
@TestPropertySource(properties = {
    "app.backend-strategy=fullpower",
    "spring.datasource.url=jdbc:h2:mem:fullpowerDepartments;MODE=MySQL"
})
@Import({
    FullPowerDepartmentApplicationService.class,
    DepartmentCatalogService.class,
    DepartmentDependencies.class,
    JpaDepartmentUsageGateway.class,
    JpaDepartmentRepositoryAdapter.class
})
class FullPowerDepartmentApplicationServiceTest extends DepartmentUseCaseContract {
}
