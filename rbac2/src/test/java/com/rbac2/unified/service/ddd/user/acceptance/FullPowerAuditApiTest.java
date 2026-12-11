package com.rbac2.unified.service.ddd.user.acceptance;

import com.rbac2.unified.service.port.audit.OperationLogQueryUseCase;
import org.junit.jupiter.api.Test;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.context.bean.override.mockito.MockitoSpyBean;
import static org.mockito.Mockito.verifyNoInteractions;

/** 复用操作记录的 HTTP 验收，检查查询权限及对象可见范围。 */
@ActiveProfiles(profiles = {"ddd", "fullpower"}, inheritProfiles = false)
@TestPropertySource(properties = "spring.datasource.url=jdbc:h2:mem:fp-audit;MODE=MySQL;DB_CLOSE_DELAY=-1")
class FullPowerAuditApiTest extends PermissionViewAndLogApiTest {
  @MockitoSpyBean(name = "dddOperationLogQueryService")
  private OperationLogQueryUseCase baseQueries;

  /** 审计对象的可见范围按事件发生时的部门判断。 */
  @Override
  @Test
  void 部门管理员按操作时的部门查看记录() throws Exception {
    super.部门管理员按操作时的部门查看记录();
    verifyNoInteractions(baseQueries);
  }

  /** 总管理员通过 FullPower 入口查询全局记录。 */
  @Override
  @Test
  void 总管理员查看全部记录() throws Exception {
    super.总管理员查看全部记录();
    verifyNoInteractions(baseQueries);
  }
}
