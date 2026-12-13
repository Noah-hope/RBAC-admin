package com.rbac2.unified.api.auth;

import com.rbac2.unified.api.auth.dto.LoginDTO;
import com.rbac2.unified.api.auth.vo.CurrentUserVO;
import com.rbac2.unified.api.auth.vo.LoginVO;
import com.rbac2.unified.api.shared.SharedApiMapper;
import com.rbac2.unified.api.shared.vo.ApiCheckVO;
import com.rbac2.unified.api.shared.vo.PermissionCheckVO;
import com.rbac2.unified.service.port.auth.PermissionCheckUseCase;
import com.rbac2.unified.service.port.auth.SessionUseCase;
import com.rbac2.unified.service.shared.SessionUser;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Size;
import java.util.List;
import lombok.RequiredArgsConstructor;
import org.springframework.http.CacheControl;
import org.springframework.http.HttpHeaders;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestAttribute;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import static com.rbac2.unified.api.auth.SessionInterceptor.bearerToken;

/**
 * 统一身份认证接口：登录、注销、当前用户信息，以及供业务应用调用的前端权限和接口权限检查。
 *
 * <p>目标应用取自 X-Application-Code 请求头；不传时令牌只能适用于一个应用。
 */
@RestController
@RequestMapping("/auth")
@RequiredArgsConstructor
public class SessionController {

  /** 指定目标应用编码的请求头。 */
  public static final String APPLICATION_HEADER = "X-Application-Code";

  private final PermissionCheckUseCase permissions;
  private final SessionUseCase sessions;

  /** 账号密码登录，按客户端地址限制失败次数；响应含令牌，禁止缓存。 */
  @PostMapping("/login")
  public ResponseEntity<LoginVO> login(
      @Valid
      @RequestBody
      LoginDTO request,
      HttpServletRequest http) {
    return ResponseEntity.ok()
        .cacheControl(CacheControl.noStore())
        .body(AuthApiMapper.toVO(sessions.login(AuthApiMapper.toCommand(request), http.getRemoteAddr())));
  }

  /** 返回当前用户及其在目标应用中的权限。 */
  @GetMapping("/me")
  public CurrentUserVO me(
      @RequestAttribute(SessionInterceptor.ACTOR)
      SessionUser actor,
      @RequestAttribute(SessionInterceptor.AUDIENCE)
      List<String> audience,
      @RequestHeader(value = APPLICATION_HEADER, required = false)
      String app) {
    return AuthApiMapper.toVO(permissions.current(actor, sessions.applicationContext(audience, app)));
  }

  /** 检查当前用户在目标应用中是否拥有某个前端权限编码；编码格式由接入系统决定，未登记的编码返回 false。 */
  @GetMapping("/permissions/{permission}")
  public PermissionCheckVO frontend(
      @RequestAttribute(SessionInterceptor.ACTOR)
      SessionUser actor,
      @PathVariable
      @Size(max = 64)
      String permission,
      @RequestAttribute(SessionInterceptor.AUDIENCE)
      List<String> audience,
      @RequestHeader(value = APPLICATION_HEADER, required = false)
      String app) {
    return SharedApiMapper.toVO(permissions.checkPermission(actor.id(), sessions.applicationContext(audience, app), permission));
  }

  /** 检查当前用户在目标应用中是否可以调用某个已登记的接口。 */
  @GetMapping("/api-permissions/{operationId}")
  public ApiCheckVO api(
      @RequestAttribute(SessionInterceptor.ACTOR)
      SessionUser actor,
      @PathVariable
      @Size(min = 1, max = 128)
      String operationId,
      @RequestAttribute(SessionInterceptor.AUDIENCE)
      List<String> audience,
      @RequestHeader(value = APPLICATION_HEADER, required = false)
      String app) {
    return SharedApiMapper.toVO(permissions.checkApi(actor.id(), sessions.applicationContext(audience, app), operationId));
  }

  /** 注销当前令牌对应的会话，成功返回 204。 */
  @PostMapping("/logout")
  public ResponseEntity<Void> logout(
      @RequestHeader(value = HttpHeaders.AUTHORIZATION, required = false)
      String authorization) {
    sessions.logout(bearerToken(authorization));
    return ResponseEntity.noContent().build();
  }
}
