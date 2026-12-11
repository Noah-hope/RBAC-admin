package com.rbac2.unified.service.ddd.user.acceptance;

import com.rbac2.unified.service.port.department.DepartmentUseCase;
import org.junit.jupiter.api.Test;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.context.bean.override.mockito.MockitoSpyBean;
import static org.mockito.Mockito.verifyNoInteractions;

/** 复用部门 HTTP 验收，要求部门入口独立执行。 */
@ActiveProfiles(profiles = {"ddd", "fullpower"}, inheritProfiles = false)
@TestPropertySource(properties = "spring.datasource.url=jdbc:h2:mem:fp-department;MODE=MySQL;DB_CLOSE_DELAY=-1")
class FullPowerDepartmentApiTest extends DepartmentUserApiTest {
  @MockitoSpyBean(name = "dddDepartmentService")
  private DepartmentUseCase baseDepartments;

  /** 部门范围由 FullPower 计算。 */
  @Override
  @Test
  void 部门树按管理范围返回() throws Exception {
    super.部门树按管理范围返回();
    verifyNoInteractions(baseDepartments);
  }

  /** 部门变更和成功审计由 FullPower 保存。 */
  @Override
  @Test
  void 总管理员新增和修改部门并写入操作记录() throws Exception {
    super.总管理员新增和修改部门并写入操作记录();
    verifyNoInteractions(baseDepartments);
  }

  /** 部门调整上级时阻止形成循环。 */
  @Override
  @Test
  void 部门移动防环和不存在的部门() throws Exception {
    super.部门移动防环和不存在的部门();
    verifyNoInteractions(baseDepartments);
  }
}
