package com.rbac2.unified.infrastructure.security;

import com.rbac2.unified.api.auth.SessionController;
import com.rbac2.unified.api.shared.request.BearerToken;
import com.rbac2.unified.service.port.auth.SessionUseCase;
import com.rbac2.unified.service.port.auth.result.AuthenticatedSessionResult;
import com.rbac2.unified.service.port.common.CurrentIdentity;
import com.rbac2.unified.service.port.common.CurrentIdentityGateway;
import com.rbac2.unified.service.port.error.BusinessException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import lombok.RequiredArgsConstructor;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.web.context.request.RequestAttributes;
import org.springframework.web.context.request.RequestContextHolder;
import org.springframework.web.method.HandlerMethod;
import org.springframework.web.servlet.HandlerInterceptor;
import org.springframework.web.servlet.config.annotation.InterceptorRegistry;
import org.springframework.web.servlet.config.annotation.WebMvcConfigurer;

/** 在 MVC 分派后按实际处理方法识别登录入口，异常沿用统一响应。 */
@RequiredArgsConstructor
public final class SessionAuthentication implements WebMvcConfigurer, HandlerInterceptor, CurrentIdentityGateway {
  private static final String IDENTITY = CurrentIdentity.class.getName();
  private final ObjectProvider<SessionUseCase> sessions;

  @Override
  public void addInterceptors(InterceptorRegistry registry) {
    registry.addInterceptor(this);
  }

  @Override
  public boolean preHandle(HttpServletRequest request, HttpServletResponse response, Object handler) {
    if (!(handler instanceof HandlerMethod method)
        || !method.getBeanType().getPackageName().startsWith("com.rbac2.unified.api.")) {
      return true;
    }
    if (method.getBeanType() == SessionController.class && method.getMethod().getName().equals("login")) {
      return true;
    }
    AuthenticatedSessionResult session = sessions.getObject().authenticate(BearerToken.require(request));
    if (!method.getBeanType().getPackageName().equals("com.rbac2.unified.api.auth")
        && !"permission-center".equals(session.applicationCode())) {
      throw BusinessException.forbidden("请登录权限管理系统");
    }
    request.setAttribute(IDENTITY, new CurrentIdentity(session.userId(), session.applicationCode()));
    return true;
  }

  @Override
  public CurrentIdentity currentIdentity() {
    RequestAttributes request = RequestContextHolder.getRequestAttributes();
    if (request != null && request.getAttribute(IDENTITY, RequestAttributes.SCOPE_REQUEST) instanceof CurrentIdentity identity) {
      return identity;
    }
    throw BusinessException.unauthenticated("未认证");
  }
}
