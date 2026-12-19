package com.rbac2.webflux.service.fullpower.application.auth;

import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import com.rbac2.webflux.service.fullpower.domain.collaboration.LoginSessionDependencies;
import com.rbac2.webflux.service.fullpower.domain.model.BusinessApplication;
import com.rbac2.webflux.service.fullpower.domain.model.LoginSession;
import com.rbac2.webflux.service.fullpower.domain.model.User;
import com.rbac2.webflux.service.fullpower.domain.repository.BusinessApplicationRepository;
import com.rbac2.webflux.service.fullpower.domain.repository.LoginSessionRepository;
import com.rbac2.webflux.service.fullpower.domain.repository.UserRepository;
import com.rbac2.webflux.service.port.auth.TokenService;
import com.rbac2.webflux.service.port.auth.TokenService.VerifiedToken;
import com.rbac2.webflux.service.port.auth.result.AuthenticatedSessionResult;
import com.rbac2.webflux.service.port.common.ResourceStatus;
import java.time.Instant;
import java.util.Set;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import reactor.core.publisher.Mono;
import reactor.test.StepVerifier;

/** 验证会话装配的订阅时机和认证失败顺序。 */
class SessionCatalogServiceTest {
  private final TokenService tokens = mock(TokenService.class);
  private final LoginSessionRepository sessions = mock(LoginSessionRepository.class);
  private final UserRepository users = mock(UserRepository.class);
  private final BusinessApplicationRepository applications = mock(BusinessApplicationRepository.class);
  private final LoginSessionDependencies dependencies = new LoginSessionDependencies(users, applications);
  private final SessionCatalogService catalog = new SessionCatalogService(tokens, sessions, dependencies);
  private final VerifiedToken verified = new VerifiedToken(new byte[]{1}, "1", "course");

  @Test
  @DisplayName("组装认证链时不验签，每次订阅重新验签查库，注销后不能复用上次结果")
  void verifyOnEverySubscription() {
    when(tokens.verify("token")).thenReturn(verified);
    when(sessions.findByTokenHash(verified.hash()))
        .thenReturn(Mono.just(new LoginSession(1L, 2L, Instant.MAX)))
        .thenReturn(Mono.empty());
    when(users.findById(1L)).thenReturn(Mono.just(user(ResourceStatus.ACTIVE)));
    BusinessApplication course = new BusinessApplication(2L, "course", ResourceStatus.ACTIVE);
    when(applications.findById(2L)).thenReturn(Mono.just(course));

    Mono<AuthenticatedSessionResult> authentication = catalog.authenticate("token");
    verifyNoInteractions(tokens, sessions, users, applications);
    StepVerifier.create(authentication)
        .expectNext(new AuthenticatedSessionResult(1L, "course"))
        .verifyComplete();
    StepVerifier.create(authentication)
        .expectErrorMessage("会话已失效")
        .verify();
    verify(tokens, times(2)).verify("token");
    verify(sessions, times(2)).findByTokenHash(verified.hash());
  }

  @Test
  @DisplayName("会话到期瞬间即失效，不读取用户或应用")
  void expiredAtBoundary() {
    LoginSession session = new LoginSession(1L, 2L, Instant.EPOCH).attach(dependencies);
    StepVerifier.create(session.authenticate(verified, Instant.EPOCH))
        .expectErrorMessage("会话无效")
        .verify();
    verifyNoInteractions(users, applications);
  }

  @Test
  @DisplayName("用户缺失时终止认证，不再查询应用")
  void missingUser() {
    when(users.findById(1L)).thenReturn(Mono.empty());
    LoginSession session = new LoginSession(1L, 2L, Instant.MAX).attach(dependencies);
    StepVerifier.create(session.authenticate(verified, Instant.EPOCH))
        .expectErrorMessage("用户不存在")
        .verify();
    verifyNoInteractions(applications);
  }

  @Test
  @DisplayName("账号停用且应用缺失时，先报告应用不可用")
  void missingApplicationBeforeStatusCheck() {
    when(users.findById(1L)).thenReturn(Mono.just(user(ResourceStatus.DISABLED)));
    when(applications.findById(2L)).thenReturn(Mono.empty());
    LoginSession session = new LoginSession(1L, 2L, Instant.MAX).attach(dependencies);
    StepVerifier.create(session.authenticate(verified, Instant.EPOCH))
        .expectErrorMessage("应用不可用")
        .verify();
  }

  private User user(ResourceStatus status) {
    return new User(1L, "example", "测试", "10000", status, Set.of());
  }
}
