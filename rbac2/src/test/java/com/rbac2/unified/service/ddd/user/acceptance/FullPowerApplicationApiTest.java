package com.rbac2.unified.service.ddd.user.acceptance;

import com.rbac2.unified.service.port.api.ApiUseCase;
import org.junit.jupiter.api.Test;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.context.bean.override.mockito.MockitoSpyBean;
import static org.mockito.Mockito.verifyNoInteractions;

/** 复用应用接口管理的验收，检查登记、编辑和移除均由 FullPower 执行。 */
@ActiveProfiles(profiles = {"ddd", "fullpower"}, inheritProfiles = false)
@TestPropertySource(properties = {
    "spring.datasource.url=jdbc:h2:mem:fp-api;MODE=MySQL;DB_CLOSE_DELAY=-1",
    "rbac.auth.fullpower.enabled=true",
    "rbac.constraint.fullpower.enabled=true"
})
class FullPowerApplicationApiTest extends ApplicationApiTest {
  @MockitoSpyBean(name = "dddApiService")
  private ApiUseCase baseApis;

  /** 登记、分页查询和部分编辑走 FullPower 入口。 */
  @Override
  @Test
  void 登记查询和编辑API() throws Exception {
    super.登记查询和编辑API();
    verifyNoInteractions(baseApis);
  }

  /** 验证数据库唯一冲突仍按 API 契约响应。 */
  @Override
  @Test
  void 同一应用内API唯一() throws Exception {
    super.同一应用内API唯一();
    verifyNoInteractions(baseApis);
  }

  /** 移除登记保留权限，仅清除接口关联。 */
  @Override
  @Test
  void 移除API只删除权限关联() throws Exception {
    super.移除API只删除权限关联();
    verifyNoInteractions(baseApis);
  }
}
