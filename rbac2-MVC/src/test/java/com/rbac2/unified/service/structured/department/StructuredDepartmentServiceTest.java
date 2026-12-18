package com.rbac2.unified.service.structured.department;

import com.rbac2.unified.service.port.department.DepartmentUseCaseContract;
import org.springframework.context.annotation.Import;
import org.springframework.test.context.TestPropertySource;

/** 默认策略下验证结构化部门服务。 */
@TestPropertySource(properties = "spring.datasource.url=jdbc:h2:mem:departments;MODE=MySQL")
@Import(StructuredDepartmentService.class)
class StructuredDepartmentServiceTest extends DepartmentUseCaseContract {
}
