package com.rbac2.unified.service.fullpower.application.auth;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoMoreInteractions;
import static org.mockito.Mockito.when;

import com.rbac2.unified.service.fullpower.domain.collaboration.LoginSessionDependencies;
import com.rbac2.unified.service.fullpower.domain.collaboration.UserDependencies;
import com.rbac2.unified.service.fullpower.domain.gateway.PermissionCatalogGateway;
import com.rbac2.unified.service.fullpower.domain.model.BusinessApplication;
import com.rbac2.unified.service.fullpower.domain.model.LoginSession;
import com.rbac2.unified.service.fullpower.domain.model.PermissionCatalog;
import com.rbac2.unified.service.fullpower.domain.model.User;
import com.rbac2.unified.service.fullpower.domain.repository.BusinessApplicationRepository;
import com.rbac2.unified.service.fullpower.domain.repository.LoginSessionRepository;
import com.rbac2.unified.service.fullpower.domain.repository.RoleRepository;
import com.rbac2.unified.service.fullpower.domain.repository.UserRepository;
import com.rbac2.unified.service.port.auth.TokenService;
import com.rbac2.unified.service.port.auth.command.LoginCommand;
import com.rbac2.unified.service.port.common.ResourceStatus;
import java.time.Instant;
import java.util.Optional;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

@DisplayName("FullPower 会话目录")
class SessionCatalogServiceTest {

  @Test
  @DisplayName("目录装配用户新签发的会话，无需重新查询就能注销")
  void attachIssuedSession() {
    UserDependencies dependencies = mock(UserDependencies.class);
    UserRepository users = mock(UserRepository.class);
    LoginSessionRepository sessions = mock(LoginSessionRepository.class);
    BusinessApplicationRepository applications = mock(BusinessApplicationRepository.class);
    PermissionCatalogGateway gateway = mock(PermissionCatalogGateway.class);
    PermissionCatalog permissions = mock(PermissionCatalog.class);
    when(gateway.loadAll()).thenReturn(permissions);
    SessionCatalogService catalog = new SessionCatalogService(dependencies, new LoginSessionDependencies(sessions),
        applications, gateway);
    when(dependencies.users()).thenReturn(users);
    when(dependencies.roles()).thenReturn(mock(RoleRepository.class));
    BusinessApplication app = BusinessApplication.restore(2L, "course", "课程", ResourceStatus.ACTIVE);
    when(applications.findByCode("course")).thenReturn(Optional.of(app));
    User user = mock(User.class);
    when(users.findByUsername("alice")).thenReturn(Optional.of(user));
    when(user.attach(dependencies)).thenReturn(user);
    Instant expiry = Instant.parse("2030-01-01T00:00:00Z");
    LoginSession issued = LoginSession.create(new TokenService.IssuedToken("test", new byte[32]), 1L, 2L, expiry);
    when(user.login(eq("password"), eq(app), any(), eq(permissions), eq(expiry))).thenReturn(issued);

    LoginSession session = catalog.login(new LoginCommand("alice", "password", "course"), expiry);
    assertThat(session).isSameAs(issued);
    session.logout();
    verify(sessions).delete(issued);
    verifyNoMoreInteractions(sessions);
  }
}
