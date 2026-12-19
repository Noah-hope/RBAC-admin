package com.rbac2.unified.service.ddd.application.user;

import com.rbac2.unified.infrastructure.config.DddConstraintConfiguration;
import com.rbac2.unified.infrastructure.persistence.adapter.ddd.JpaApiRepositoryAdapter;
import com.rbac2.unified.infrastructure.persistence.adapter.ddd.JpaAuthorizationRuleRepositoryAdapter;
import com.rbac2.unified.infrastructure.persistence.adapter.ddd.JpaBusinessApplicationRepositoryAdapter;
import com.rbac2.unified.infrastructure.persistence.adapter.ddd.JpaDepartmentRepositoryAdapter;
import com.rbac2.unified.infrastructure.persistence.adapter.ddd.JpaLoginSessionRepositoryAdapter;
import com.rbac2.unified.infrastructure.persistence.adapter.ddd.JpaPermissionRepositoryAdapter;
import com.rbac2.unified.infrastructure.persistence.adapter.ddd.JpaRoleRepositoryAdapter;
import com.rbac2.unified.infrastructure.persistence.adapter.ddd.JpaUserRepositoryAdapter;
import com.rbac2.unified.infrastructure.security.BCryptPasswordHasher;
import com.rbac2.unified.infrastructure.security.ProtectedData;
import com.rbac2.unified.service.ddd.application.auth.DddPermissionCheckApplicationService;
import com.rbac2.unified.service.port.user.UserUseCaseContract;
import org.springframework.context.annotation.Import;
import org.springframework.test.context.TestPropertySource;

/** 使用 DDD 领域仓储验证用户用例。 */
@TestPropertySource(properties = {
    "app.backend-strategy=ddd",
    "spring.datasource.url=jdbc:h2:mem:dddUsers;MODE=MySQL"
})
@Import({
    DddUserApplicationService.class,
    JpaApiRepositoryAdapter.class,
    JpaBusinessApplicationRepositoryAdapter.class,
    JpaPermissionRepositoryAdapter.class,
    JpaAuthorizationRuleRepositoryAdapter.class,
    JpaDepartmentRepositoryAdapter.class,
    JpaUserRepositoryAdapter.class,
    JpaRoleRepositoryAdapter.class,
    JpaLoginSessionRepositoryAdapter.class,
    BCryptPasswordHasher.class,
    ProtectedData.class,
    DddConstraintConfiguration.class,
    DddPermissionCheckApplicationService.class
})
class DddUserApplicationServiceTest extends UserUseCaseContract {
}
