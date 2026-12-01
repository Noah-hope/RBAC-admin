package com.rbac.rbac1unified.service.ddd;

import static com.rbac.rbac1unified.service.ddd.DddBoundary.call;
import static com.rbac.rbac1unified.service.ddd.DddBoundary.run;
import static com.rbac.rbac1unified.service.ddd.DddBoundary.sessionUser;

import com.rbac.rbac1unified.dto.LoginDTO;
import com.rbac.rbac1unified.service.SessionService;
import com.rbac.rbac1unified.service.ddd.application.auth.AccessApplicationService;
import com.rbac.rbac1unified.service.ddd.application.auth.LoginCommand;
import com.rbac.rbac1unified.service.ddd.application.auth.SessionApplicationService;
import com.rbac.rbac1unified.vo.LoginVO;
import java.util.List;
import lombok.RequiredArgsConstructor;
import org.springframework.context.annotation.Profile;
import org.springframework.stereotype.Service;

/** 接入 DDD 业务用例，保持 SessionService 的共用接口契约。 */
@Service
@Profile("ddd")
@RequiredArgsConstructor
public class DddSessionService implements SessionService {

  private final SessionApplicationService sessions;
  private final AccessApplicationService access;

  /** {@inheritDoc} */
  @Override
  public LoginVO login(LoginDTO request, String address) {
    LoginCommand command =
        new LoginCommand(
            request.username(),
            request.password(),
            request.systems());
    return call(() -> DddResponses.login(sessions.login(command, address)));
  }

  /** {@inheritDoc} */
  @Override
  public AuthenticatedSession authenticate(String token) {
    return call(() -> {
      com.rbac.rbac1unified.service.ddd.application.auth.AuthenticatedSession session =
          access.authenticate(token);
      return new AuthenticatedSession(sessionUser(session.operator()), session.audience());
    });
  }

  /** {@inheritDoc} */
  @Override
  public void logout(String token) {
    run(() -> sessions.logout(token));
  }

  /** {@inheritDoc} */
  @Override
  public String applicationContext(List<String> audience, String applicationCode) {
    return call(() -> com.rbac.rbac1unified.service.ddd.application.auth.AuthenticatedSession.applicationContext(audience, applicationCode));
  }
}
