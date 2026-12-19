package com.rbac2.unified.service.ddd.application.department;

import com.rbac2.unified.infrastructure.persistence.adapter.ddd.JpaDepartmentRepositoryAdapter;
import com.rbac2.unified.infrastructure.persistence.gateway.shared.JpaDepartmentUsageGateway;
import com.rbac2.unified.service.port.department.DepartmentUseCaseContract;
import org.springframework.context.annotation.Import;
import org.springframework.test.context.TestPropertySource;

/** 通过 DDD 仓储适配器验证部门应用服务。 */
@TestPropertySource(properties = {
    "app.backend-strategy=ddd",
    "spring.datasource.url=jdbc:h2:mem:dddDepartments;MODE=MySQL"
})
@Import({DddDepartmentApplicationService.class, JpaDepartmentRepositoryAdapter.class, JpaDepartmentUsageGateway.class})
class DddDepartmentApplicationServiceTest extends DepartmentUseCaseContract {
}
