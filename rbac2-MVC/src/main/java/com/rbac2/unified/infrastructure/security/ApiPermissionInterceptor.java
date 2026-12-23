package com.rbac2.unified.infrastructure.security;

import com.rbac2.unified.api.shared.security.ApiPermission;
import com.rbac2.unified.service.port.auth.PermissionCheckUseCase;
import com.rbac2.unified.service.port.error.BusinessException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import lombok.RequiredArgsConstructor;
import org.springframework.web.method.HandlerMethod;
import org.springframework.web.servlet.HandlerInterceptor;

/** 【GRASP 13.8 间接性】会话认证后，拦截器从方法注解取出操作标识，交给鉴权用例检查当前应用的访问权。 */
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
