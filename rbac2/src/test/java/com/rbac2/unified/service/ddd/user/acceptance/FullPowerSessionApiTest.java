package com.rbac2.unified.service.ddd.user.acceptance;

import com.rbac2.unified.service.port.auth.SessionUseCase;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.context.bean.override.mockito.MockitoSpyBean;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;

/** 在 DDD Profile 中用 FullPower 登录复跑同一套会话验收。 */
@TestPropertySource(properties = {
    "spring.datasource.url=jdbc:h2:mem:fullpower-login-ddd;MODE=MySQL;DB_CLOSE_DELAY=-1",
    "rbac.auth.fullpower.enabled=true"
})
class FullPowerSessionApiTest extends SessionApiTest {
  @MockitoSpyBean(name = "dddSessionService")
  private SessionUseCase baseline;

  /** 使用原契约验证响应、摘要与后续会话，确认登录入口已由 FullPower 执行。 */
  @Override
  @Test
  @DisplayName("RBAC2：FullPower 登录签发可由 DDD 会话读取的摘要令牌")
  void 登录成功签发令牌并只保存摘要() throws Exception {
    super.登录成功签发令牌并只保存摘要();
    verify(baseline, never()).login(any(), anyString());
  }
}
