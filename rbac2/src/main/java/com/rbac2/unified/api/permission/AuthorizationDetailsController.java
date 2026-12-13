package com.rbac2.unified.api.permission;

import com.rbac2.unified.api.permission.vo.AuthorizationVO;
import com.rbac2.unified.service.port.auth.PermissionCheckUseCase;
import com.rbac2.unified.service.port.auth.query.ApplicationAccessQuery;
import com.rbac2.unified.service.port.permission.AuthorizationQueryUseCase;
import com.rbac2.unified.service.shared.SessionUser;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.*;
import static com.rbac2.unified.api.auth.SessionInterceptor.ACTOR;
import static com.rbac2.unified.api.shared.dto.Formats.MAX_ID;

/** RBAC2 管理授权明细与本人应用访问预览。 */
@RestController
@RequestMapping("/api/v1")
@RequiredArgsConstructor
public class AuthorizationDetailsController {
  private final AuthorizationQueryUseCase query;
  private final PermissionCheckUseCase checks;

  /** 查询管理范围内用户的授权详情。 */
  @GetMapping("/users/{userId}/authorization")
  public AuthorizationVO.UserDetails user(
      @RequestAttribute(ACTOR)
      SessionUser actor,
      @PathVariable
      @Positive
      @Max(MAX_ID)
      long userId) {
    return PermissionApiMapper.toVO(query.user(actor, userId));
  }

  /** 预览当前账号对目标应用与接口的访问资格。 */
  @GetMapping("/me/application-access")
  public AuthorizationVO.Access access(
      @RequestAttribute(ACTOR)
      SessionUser actor,
      @RequestParam
      @Size(min = 1, max = 64)
      String applicationCode,
      @RequestParam(required = false)
      @Size(min = 1, max = 128)
      String operationId,
      @RequestParam(defaultValue = "1")
      @Positive
      int page,
      @RequestParam(defaultValue = "20")
      @Positive
      @Max(100)
      int pageSize) {
    return PermissionApiMapper.toVO(
        checks.applicationAccess(actor.id(), new ApplicationAccessQuery(applicationCode, operationId, page, pageSize)));
  }
}
