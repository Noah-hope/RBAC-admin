package com.rbac2.unified.service.fullpower.application.auth;

import com.rbac2.unified.service.fullpower.domain.auth.LoginAccount;
import com.rbac2.unified.service.fullpower.domain.auth.LoginAccount.AccessToken;
import com.rbac2.unified.service.fullpower.domain.auth.LoginAccount.Credentials;
import com.rbac2.unified.service.fullpower.domain.auth.LoginAccountRepository;
import com.rbac2.unified.service.fullpower.domain.auth.LoginApplicationGateway;
import com.rbac2.unified.service.fullpower.domain.auth.LoginIdentityGateway;
import com.rbac2.unified.service.port.auth.command.SignInCommand;
import com.rbac2.unified.service.port.auth.gateway.LoginAttemptGuard;
import com.rbac2.unified.service.shared.AuthenticationFailure;
import lombok.RequiredArgsConstructor;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Service;
import static com.rbac2.unified.service.shared.AuthenticationFailure.Reason.UNAUTHENTICATED;

/** 加载并装配登录账号，使账号校验遵循共享的来源地址限流。 */
@Service
@RequiredArgsConstructor
@ConditionalOnProperty(name = "rbac.auth.fullpower.enabled", havingValue = "true")
public class LoginCatalogService {
  private final LoginAccountRepository accounts;
  private final LoginApplicationGateway applications;
  private final LoginIdentityGateway identity;
  private final LoginAttemptGuard attempts;

  /** 查找账号，把实际登录交给领域对象，只在凭据错误时增加尝试计数。 */
  public AccessToken login(SignInCommand command, String address) {
    attempts.requireAvailable(address);
    try {
      Credentials credentials = accounts.findByUsername(command.username())
          .orElseThrow(() -> new AuthenticationFailure(UNAUTHENTICATED));
      LoginAccount account = new LoginAccount(credentials, accounts, applications, identity);
      AccessToken session = account.login(command.password(), command.systems());
      attempts.recordSuccess(address);
      return session;
    } catch (AuthenticationFailure failure) {
      if (failure.reason == UNAUTHENTICATED) {
        attempts.recordFailure(address);
      }
      throw failure;
    }
  }
}
