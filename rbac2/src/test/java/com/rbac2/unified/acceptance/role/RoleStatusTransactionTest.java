package com.rbac2.unified.acceptance.role;

import com.rbac2.unified.acceptance.support.ManagementApiTestSupport;
import com.rbac2.unified.service.ddd.application.role.RoleResultMapper;
import com.rbac2.unified.service.port.lifecycle.ResourceLifecycleUseCase;
import com.rbac2.unified.service.port.role.RoleUseCase;
import com.rbac2.unified.service.port.role.command.ConfigureRoleCommand;
import com.rbac2.unified.service.shared.SessionUser;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.context.bean.override.mockito.MockitoSpyBean;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doThrow;

/** 角色状态、成功审计与授权详情必须在同一次用例中提交。 */
@TestPropertySource(properties = "spring.datasource.url=jdbc:h2:mem:role-status-tx;MODE=MySQL;DB_CLOSE_DELAY=-1")
class RoleStatusTransactionTest extends ManagementApiTestSupport {
  @Autowired
  private RoleUseCase roles;
  @Autowired
  private ResourceLifecycleUseCase lifecycle;
  @MockitoSpyBean
  private RoleResultMapper roleMapper;

  @Test
  void rollsBackStatusWhenAuthorizationDetailsFail() {
    SessionUser actor = new SessionUser(id("select id from sys_user where username='admin'"),
        "admin", "总管理员", null, "TOTAL_ADMIN");
    long role = roles.create(actor, new ConfigureRoleCommand("事务验证角色", "事务验证", List.of(), List.of())).id();
    long before = count("select count(*) from sys_operation_log");
    IllegalStateException failure = new IllegalStateException("读取授权详情失败");
    doThrow(failure).when(roleMapper).toAuthorizationResult(any(), any(), any(), any());

    assertThatThrownBy(() -> lifecycle.changeRoleStatus(actor, role, "DISABLED")).isSameAs(failure);
    assertThat(jdbc.queryForObject("select status from sys_role where id=?", String.class, role)).isEqualTo("ACTIVE");
    assertThat(count("select count(*) from sys_operation_log")).isEqualTo(before);
  }
}
