package com.rbac2.unified.service.structured.user;

import com.rbac2.unified.infrastructure.security.BCryptPasswordHasher;
import com.rbac2.unified.infrastructure.security.ProtectedData;
import com.rbac2.unified.service.port.user.UserUseCaseContract;
import com.rbac2.unified.service.structured.auth.StructuredPermissionCheckService;
import com.rbac2.unified.service.structured.constraint.StructuredConstraints;
import com.rbac2.unified.service.structured.constraint.policy.CardinalityPolicy;
import com.rbac2.unified.service.structured.constraint.policy.CooccurrencePolicy;
import com.rbac2.unified.service.structured.constraint.policy.MutexPolicy;
import com.rbac2.unified.service.structured.department.DepartmentScope;
import com.rbac2.unified.service.structured.role.StructuredGrants;
import org.springframework.context.annotation.Import;
import org.springframework.test.context.TestPropertySource;

/** 使用结构化服务验证用户用例。 */
@TestPropertySource(properties = "spring.datasource.url=jdbc:h2:mem:structuredUsers;MODE=MySQL")
@Import({DepartmentScope.class, StructuredUserService.class, StructuredGrants.class, StructuredConstraints.class,
    CardinalityPolicy.class, MutexPolicy.class, CooccurrencePolicy.class,
    StructuredPermissionCheckService.class, ProtectedData.class, BCryptPasswordHasher.class})
class StructuredUserServiceTest extends UserUseCaseContract {
}
