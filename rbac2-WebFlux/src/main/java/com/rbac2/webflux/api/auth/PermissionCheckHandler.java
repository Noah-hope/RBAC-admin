package com.rbac2.webflux.api.auth;

import com.rbac2.webflux.service.port.auth.PermissionCheckUseCase;
import com.rbac2.webflux.service.port.error.BusinessException;
import java.util.regex.Pattern;
import lombok.RequiredArgsConstructor;
import org.springframework.http.CacheControl;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Component;
import org.springframework.web.reactive.function.server.ServerRequest;
import org.springframework.web.reactive.function.server.ServerResponse;
import reactor.core.publisher.Mono;

/** 函数式 HTTP 入口，负责路径校验与响应映射。 */
@Component
@RequiredArgsConstructor
public class PermissionCheckHandler {
  private static final Pattern IDENTIFIER = Pattern.compile("^(?![.]{1,2}$)[A-Za-z0-9._:-]+$");
  private final PermissionCheckUseCase useCase;

  /** 获取当前身份。 */
  public Mono<ServerResponse> getIdentityCurrentUser(ServerRequest request) {
    return useCase.getIdentityCurrentUser()
        .map(AuthApiMapper::toVO)
        .flatMap(this::ok);
  }

  /** 检查单个菜单或按钮。 */
  public Mono<ServerResponse> checkIdentityPermission(ServerRequest request) {
    String permission = identifier(request, "permission", 96, "权限");
    return useCase.checkIdentityPermission(permission)
        .map(AuthApiMapper::toVO)
        .flatMap(this::ok);
  }

  /** 列出可调用的接口。 */
  public Mono<ServerResponse> listApiAuthorities(ServerRequest request) {
    return useCase.listApiAuthorities()
        .map(AuthApiMapper::toVO)
        .flatMap(this::ok);
  }

  /** 查询指定接口。 */
  public Mono<ServerResponse> getApiAuthority(ServerRequest request) {
    String operationId = identifier(request, "operationId", 128, "接口");
    return useCase.getApiAuthority(operationId)
        .map(allowed -> AuthApiMapper.toVO(operationId, allowed))
        .flatMap(this::ok);
  }

  /** 校验与 MVC 相同的标识长度和字符范围，错误不返回原值。 */
  private String identifier(ServerRequest request, String name, int max, String label) {
    String value = request.pathVariable(name);
    if (value.isEmpty() || value.length() > max) {
      throw BusinessException.invalidInput(name + " 长度须为 1 至 " + max + " 个字符");
    }
    if (!IDENTIFIER.matcher(value).matches()) {
      throw BusinessException.invalidInput(label + "标识格式不正确");
    }
    return value;
  }

  private Mono<ServerResponse> ok(Object body) {
    return ServerResponse.ok()
        .contentType(MediaType.APPLICATION_JSON)
        .cacheControl(CacheControl.noStore())
        .bodyValue(body);
  }
}
