package com.rbac.rbac1unified.controller;

import static com.rbac.rbac1unified.controller.SessionInterceptor.ACTOR;
import static com.rbac.rbac1unified.dto.Formats.MAX_ID;

import com.rbac.rbac1unified.service.AuthorizationQueryService;
import com.rbac.rbac1unified.service.PermissionCheckService;
import com.rbac.rbac1unified.service.SessionUser;
import com.rbac.rbac1unified.vo.AuthorizationVO;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.*;

/** RBAC2 管理授权明细与本人应用访问预览。 */
@RestController
@RequestMapping("/api/v1")
@RequiredArgsConstructor
public class AuthorizationDetailsController {
  private final AuthorizationQueryService query;
  private final PermissionCheckService checks;

  /** 查询管理范围内用户的授权详情。 */
  @GetMapping("/users/{userId}/authorization")
  public AuthorizationVO.UserDetails user(@RequestAttribute(ACTOR) SessionUser actor,
      @PathVariable @Positive @Max(MAX_ID) long userId) {
    return query.user(actor, userId);
  }

  /** 预览当前账号对目标应用与接口的访问资格。 */
  @GetMapping("/me/application-access")
  public AuthorizationVO.Access access(@RequestAttribute(ACTOR) SessionUser actor,
      @RequestParam @Size(min = 1, max = 64) String applicationCode,
      @RequestParam(required = false) @Size(min = 1, max = 128) String operationId,
      @RequestParam(defaultValue = "1") @Positive int page,
      @RequestParam(defaultValue = "20") @Positive @Max(100) int pageSize) {
    return checks.applicationAccess(actor.id(), applicationCode, operationId, page, pageSize);
  }
}
