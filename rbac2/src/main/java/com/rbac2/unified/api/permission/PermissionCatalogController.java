package com.rbac2.unified.api.permission;

import com.rbac2.unified.api.permission.vo.PermissionCatalogVO;
import com.rbac2.unified.service.port.permission.PermissionCatalogUseCase;
import com.rbac2.unified.service.shared.SessionUser;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.*;
import static com.rbac2.unified.api.auth.SessionInterceptor.ACTOR;

/** 权限目录接口：按应用分组列出全部权限，供角色编辑和授权页面选择。 */
@RestController
@RequiredArgsConstructor
public class PermissionCatalogController {

  private final PermissionCatalogUseCase service;

  /** 返回完整权限目录，不分页。 */
  @GetMapping("/api/v1/permission-catalog")
  public PermissionCatalogVO catalog(
      @RequestAttribute(ACTOR)
      SessionUser actor) {
    return PermissionApiMapper.toVO(service.catalog(actor));
  }
}
