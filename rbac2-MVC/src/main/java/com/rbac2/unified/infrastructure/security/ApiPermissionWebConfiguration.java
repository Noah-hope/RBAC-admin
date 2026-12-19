package com.rbac2.unified.infrastructure.security;

import lombok.RequiredArgsConstructor;
import org.springframework.web.servlet.config.annotation.InterceptorRegistry;
import org.springframework.web.servlet.config.annotation.WebMvcConfigurer;

/** 先建立请求身份，再使用当前会话检查 API 操作权限。 */
@RequiredArgsConstructor
public class ApiPermissionWebConfiguration implements WebMvcConfigurer {
  private final SessionAuthentication authentication;
  private final ApiPermissionInterceptor permissions;

  @Override
  public void addInterceptors(InterceptorRegistry registry) {
    registry.addInterceptor(authentication);
    registry.addInterceptor(permissions);
  }
}
