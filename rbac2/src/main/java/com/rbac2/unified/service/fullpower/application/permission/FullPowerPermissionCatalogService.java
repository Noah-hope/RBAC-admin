package com.rbac2.unified.service.fullpower.application.permission;

import com.rbac2.unified.service.port.permission.PermissionCatalogUseCase;
import com.rbac2.unified.service.port.permission.result.PermissionCatalogResult;
import com.rbac2.unified.service.shared.ManagementFailure;
import com.rbac2.unified.service.shared.SessionUser;
import lombok.RequiredArgsConstructor;
import org.springframework.context.annotation.Primary;
import org.springframework.context.annotation.Profile;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import static com.rbac2.unified.service.shared.ManagementFailure.Reason.FORBIDDEN;

/** 通过只读端口查询配置角色所需的权限目录。 */
@Service
@Primary
@Profile("fullpower")
@RequiredArgsConstructor
public class FullPowerPermissionCatalogService implements PermissionCatalogUseCase {
  private final PermissionCatalogReader reader;

  /** 总管理员与部门管理员均可查看完整目录。 */
  @Override
  @Transactional(readOnly = true)
  public PermissionCatalogResult catalog(SessionUser actor) {
    if (!"TOTAL_ADMIN".equals(actor.managementRole()) && !"DEPARTMENT_ADMIN".equals(actor.managementRole())) {
      throw new ManagementFailure(FORBIDDEN, "当前角色无权管理用户和部门。");
    }
    return reader.read();
  }
}
