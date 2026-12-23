package com.rbac2.unified;

import org.junit.jupiter.api.DisplayName;
import org.springframework.test.context.TestPropertySource;

@DisplayName("BE-R14-01 DDD 接口验收")
@TestPropertySource(properties = "app.backend-strategy=ddd")
class DddTest extends MvcContract implements SessionCases, BoundaryCases, DepartmentCases, UserCases,
    RoleCases, ApplicationCases, CatalogCases, ConstraintCases, SecurityCases {
}
