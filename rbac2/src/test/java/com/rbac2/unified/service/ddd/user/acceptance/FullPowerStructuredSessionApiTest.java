package com.rbac2.unified.service.ddd.user.acceptance;

import com.rbac2.unified.service.port.auth.SessionUseCase;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.context.bean.override.mockito.MockitoSpyBean;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;

/** 在 Structured Profile 中复用会话验收，验证两个 FullPower 模块开关可共存。 */
@ActiveProfiles(profiles = "structured", inheritProfiles = false)
@TestPropertySource(properties = {
    "spring.datasource.url=jdbc:h2:mem:fullpower-login-structured;MODE=MySQL;DB_CLOSE_DELAY=-1",
    "rbac.auth.fullpower.enabled=true",
    "rbac.constraint.fullpower.enabled=true"
})
class FullPowerStructuredSessionApiTest extends SessionApiTest {
  @MockitoSpyBean(name = "structuredSessionService")
  private SessionUseCase baseline;

  /** 共享 Controller 将登录交给 FullPower，原有会话入口仍可读取新令牌。 */
  @Override
  @Test
  @DisplayName("RBAC2：FullPower 登录签发可由结构化会话入口读取的令牌")
  void 登录成功签发令牌并只保存摘要() throws Exception {
    super.登录成功签发令牌并只保存摘要();
    verify(baseline, never()).login(any(), anyString());
  }
}
