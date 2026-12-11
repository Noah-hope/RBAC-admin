package com.rbac2.unified.service.ddd.auth;

import com.rbac2.unified.service.ddd.application.auth.AccessApplicationService;
import com.rbac2.unified.service.ddd.application.auth.LoginCommand;
import com.rbac2.unified.service.ddd.application.auth.SessionApplicationService;
import com.rbac2.unified.service.port.auth.SessionUseCase;
import com.rbac2.unified.service.port.auth.command.SignInCommand;
import com.rbac2.unified.service.port.auth.result.AuthenticatedSessionResult;
import com.rbac2.unified.service.port.auth.result.LoginResult;
import java.util.List;
import lombok.RequiredArgsConstructor;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.context.annotation.Profile;
import org.springframework.stereotype.Service;
import static com.rbac2.unified.service.ddd.shared.DddBoundary.call;
import static com.rbac2.unified.service.ddd.shared.DddBoundary.run;
import static com.rbac2.unified.service.ddd.shared.DddBoundary.sessionUser;

/** 将认证接口请求转换为 DDD 登录、会话和访问用例调用。 */
@Service
@Profile("ddd")
@Qualifier("baseSessionUseCase")
@RequiredArgsConstructor
public class DddSessionService implements SessionUseCase {

  private final SessionApplicationService sessions;
  private final AccessApplicationService access;

  /** {@inheritDoc} */
  @Override
  public LoginResult login(SignInCommand request, String address) {
    LoginCommand command =
        new LoginCommand(
            request.username(),
            request.password(),
            request.systems());
    return call(() -> {
      com.rbac2.unified.service.ddd.application.auth.LoginResult result =
          sessions.login(command, address);
      return new LoginResult(result.accessToken(), result.tokenType(), result.expiresIn());
    });
  }

  /** {@inheritDoc} */
  @Override
  public AuthenticatedSessionResult authenticate(String token) {
    return call(() -> {
      com.rbac2.unified.service.ddd.application.auth.AuthenticatedSession session =
          access.authenticate(token);
      return new AuthenticatedSessionResult(sessionUser(session.operator()), session.audience());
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
    return call(() -> com.rbac2.unified.service.ddd.application.auth.AuthenticatedSession.applicationContext(audience, applicationCode));
  }
}
