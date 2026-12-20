package com.rbac2.unified;

import org.junit.jupiter.api.DisplayName;
import org.springframework.test.context.TestPropertySource;

@DisplayName("R14 FullPower 业务验收")
@TestPropertySource(properties = "app.backend-strategy=fullpower")
class FullPowerTest extends MvcContract implements SessionCases, BoundaryCases, DepartmentCases, UserCases,
    RoleCases, ApplicationCases, CatalogCases, ConstraintCases, SecurityCases {
}
