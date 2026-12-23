package com.rbac2.unified;

import org.junit.jupiter.api.DisplayName;
import org.springframework.test.context.TestPropertySource;

@DisplayName("BE-R14-01 FullPower 接口验收")
@TestPropertySource(properties = "app.backend-strategy=fullpower")
class FullPowerTest extends MvcContract implements SessionCases, BoundaryCases, DepartmentCases, UserCases,
    RoleCases, ApplicationCases, CatalogCases, ConstraintCases, SecurityCases {
}
