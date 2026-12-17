package com.rbac2.unified.infrastructure;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.rbac2.unified.infrastructure.cache.AuthorizationCache;
import com.rbac2.unified.infrastructure.logging.OperationLogAspect;
import com.rbac2.unified.infrastructure.security.BCryptPasswordHasher;
import com.rbac2.unified.infrastructure.security.JwtTokenAdapter;
import com.rbac2.unified.infrastructure.security.ProtectedData;
import com.rbac2.unified.infrastructure.security.SessionAuthentication;
import com.rbac2.unified.service.port.auth.PermissionCheckUseCase;
import com.rbac2.unified.service.port.auth.SessionUseCase;
import com.rbac2.unified.service.port.auth.TokenService;
import com.rbac2.unified.service.port.auth.result.AuthenticatedSessionResult;
import com.rbac2.unified.service.port.auth.result.IdentityCurrentUserResult;
import com.rbac2.unified.service.port.common.CurrentIdentity;
import com.rbac2.unified.service.port.common.CurrentIdentityGateway;
import com.rbac2.unified.service.port.error.BusinessException;
import com.rbac2.unified.service.port.role.RoleUseCase;
import java.time.Instant;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.aop.aspectj.annotation.AspectJProxyFactory;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.cache.concurrent.ConcurrentMapCacheManager;
import org.springframework.data.mongodb.core.MongoTemplate;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.ValueOperations;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.web.context.request.RequestContextHolder;
import org.springframework.web.context.request.ServletRequestAttributes;
import org.springframework.web.method.HandlerMethod;

class InfrastructureTest {
  private static final String KEY = "AAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAA=";
  private final JwtTokenAdapter jwt = new JwtTokenAdapter(KEY);

  @Test
  @DisplayName("BCrypt 校验与单应用令牌的唯一性、摘要、到期和签名检查")
  void credentials() {
    BCryptPasswordHasher hasher = new BCryptPasswordHasher();
    String hash = hasher.hash("example");
    assertThat(hasher.matches("example", hash)).isTrue();
    assertThat(hasher.matches("other", hash)).isFalse();
    Instant expiry = Instant.now().plusSeconds(100);
    TokenService.IssuedToken token = jwt.issueToken(1L, "a", expiry);
    jwt.verifyToken(token.rawToken());
    assertThat(token.rawToken()).isNotEqualTo(jwt.issueToken(1L, "a", expiry).rawToken());
    assertThat(token.tokenHash()).hasSize(32).isEqualTo(jwt.hashToken(token.rawToken()));
    assertThatThrownBy(() -> jwt.verifyToken(token.rawToken() + "x")).isInstanceOf(BusinessException.class);
    assertThatThrownBy(() -> jwt.verifyToken(jwt.issueToken(1L, "a", Instant.EPOCH).rawToken()))
        .isInstanceOf(BusinessException.class);
  }

  @Test
  @DisplayName("MVC 认证使用可信会话，业务应用不能调用管理端")
  @SuppressWarnings("unchecked")
  void authentication() throws Exception {
    ObjectProvider<SessionUseCase> provider = mock(ObjectProvider.class);
    SessionUseCase sessions = mock(SessionUseCase.class);
    when(provider.getObject()).thenReturn(sessions);
    when(sessions.authenticate("abc")).thenReturn(new AuthenticatedSessionResult(7L, "course"));
    SessionAuthentication auth = new SessionAuthentication(provider);
    MockHttpServletRequest request = new MockHttpServletRequest();
    request.addHeader("Authorization", "Bearer  abc ");
    MockHttpServletResponse response = new MockHttpServletResponse();
    RequestContextHolder.setRequestAttributes(new ServletRequestAttributes(request));
    try {
      HandlerMethod me = new HandlerMethod(new com.rbac2.unified.api.auth.PermissionCheckController(
          mock(PermissionCheckUseCase.class)), "getIdentityCurrentUser");
      auth.preHandle(request, response, me);
      assertThat(auth.currentIdentity()).isEqualTo(new CurrentIdentity(7L, "course"));
      HandlerMethod manage = new HandlerMethod(new com.rbac2.unified.api.role.RoleController(
          mock(RoleUseCase.class)), "deleteRole", Long.class);
      assertThatThrownBy(() -> auth.preHandle(request, response, manage)).isInstanceOf(BusinessException.class);
    } finally {
      RequestContextHolder.resetRequestAttributes();
    }
    assertThatThrownBy(auth::currentIdentity).isInstanceOf(BusinessException.class);
  }

  @Test
  @DisplayName("四个高频用例均命中缓存，写入后重新读取并记录 MongoDB 操作")
  @SuppressWarnings("unchecked")
  void cache() {
    StringRedisTemplate redis = mock(StringRedisTemplate.class);
    ValueOperations<String, String> versions = mock(ValueOperations.class);
    Map<String, String> data = new HashMap<>();
    when(redis.opsForValue()).thenReturn(versions);
    when(versions.get(anyString())).thenAnswer(call -> data.get(call.getArgument(0)));
    doAnswer(call -> data.put(call.getArgument(0), call.getArgument(1))).when(versions).set(anyString(), anyString());
    CurrentIdentityGateway identity = () -> new CurrentIdentity(1L, "center");
    AuthorizationCache cache = new AuthorizationCache(new ConcurrentMapCacheManager(), redis, identity,
        new ObjectMapper(), new ProtectedData(KEY, "AQEBAQEBAQEBAQEBAQEBAQEBAQEBAQEBAQEBAQEBAQE="), jwt);
    PermissionCheckUseCase target = mock(PermissionCheckUseCase.class);
    IdentityCurrentUserResult result = new IdentityCurrentUserResult("1", List.of(), List.of("view"), "u", "姓名");
    when(target.getIdentityCurrentUser()).thenReturn(result);
    when(target.listApiAuthorities()).thenReturn(List.of("query"));
    when(target.getApiAuthority("query")).thenReturn(true);
    when(target.checkIdentityPermission("view")).thenReturn(true, false);
    AspectJProxyFactory reads = new AspectJProxyFactory(target);
    reads.addAspect(cache);
    PermissionCheckUseCase queries = reads.getProxy();
    for (int i = 0; i < 2; i++) {
      assertThat(queries.getIdentityCurrentUser()).isEqualTo(result);
      assertThat(queries.checkIdentityPermission("view")).isTrue();
      assertThat(queries.getApiAuthority("query")).isTrue();
      assertThat(queries.listApiAuthorities()).containsExactly("query");
    }
    verify(target).getIdentityCurrentUser();
    verify(target).listApiAuthorities();
    verify(target).getApiAuthority("query");
    MongoTemplate mongo = mock(MongoTemplate.class);
    AspectJProxyFactory writes = new AspectJProxyFactory(mock(RoleUseCase.class));
    writes.addAspect(cache);
    writes.addAspect(new OperationLogAspect(mongo, identity));
    RoleUseCase roles = writes.getProxy();
    roles.deleteRole(2L);
    verify(mongo).insert(any(Object.class), eq("operation_logs"));
    assertThat(queries.checkIdentityPermission("view")).isFalse();
    verify(target, times(2)).checkIdentityPermission("view");
  }
}
