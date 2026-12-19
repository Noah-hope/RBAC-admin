package com.rbac2.unified.infrastructure.security;

import com.rbac2.unified.api.shared.security.ApiPermission;
import com.rbac2.unified.service.port.auth.PermissionCheckUseCase;
import com.rbac2.unified.service.port.error.BusinessException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import lombok.RequiredArgsConstructor;
import org.springframework.web.method.HandlerMethod;
import org.springframework.web.servlet.HandlerInterceptor;

/** 会话认证完成后，按 Controller 声明的操作标识检查当前应用内的访问权。 */
@RequiredArgsConstructor
public final class ApiPermissionInterceptor implements HandlerInterceptor {
  private final PermissionCheckUseCase permissionCheck;

  @Override
  public boolean preHandle(HttpServletRequest request, HttpServletResponse response, Object handler) {
    if (handler instanceof HandlerMethod method) {
      ApiPermission permission = method.getMethodAnnotation(ApiPermission.class);
      if (permission != null && !permissionCheck.getApiAuthority(permission.value())) {
        throw BusinessException.forbidden("无权执行该操作");
      }
    }
    return true;
  }
}
