package com.rbac2.unified.service.ddd.user.acceptance;

import com.rbac2.unified.service.port.permission.PermissionCatalogUseCase;
import org.junit.jupiter.api.Test;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.context.bean.override.mockito.MockitoSpyBean;
import static org.mockito.Mockito.verifyNoInteractions;

/** 复用角色配置权限目录的 HTTP 验收。 */
@ActiveProfiles(profiles = {"ddd", "fullpower"}, inheritProfiles = false)
@TestPropertySource(properties = "spring.datasource.url=jdbc:h2:mem:fp-permission-catalog;MODE=MySQL;DB_CLOSE_DELAY=-1")
class FullPowerPermissionCatalogApiTest extends PermissionViewAndLogApiTest {
  @MockitoSpyBean(name = "dddPermissionCatalogService")
  private PermissionCatalogUseCase baseCatalog;

  /** 管理员读取按应用组织的目录。 */
  @Override
  @Test
  void 管理员读取完整权限目录() throws Exception {
    super.管理员读取完整权限目录();
    verifyNoInteractions(baseCatalog);
  }

  /** 普通账号不能借由角色查看权限读取管理目录。 */
  @Override
  @Test
  void 普通用户不能读取权限目录() throws Exception {
    super.普通用户不能读取权限目录();
    verifyNoInteractions(baseCatalog);
  }
}
