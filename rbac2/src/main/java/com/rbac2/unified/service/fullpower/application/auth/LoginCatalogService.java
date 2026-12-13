package com.rbac2.unified.service.fullpower.application.auth;

import com.rbac2.unified.service.fullpower.domain.auth.LoginAccount;
import com.rbac2.unified.service.fullpower.domain.auth.LoginAccountRepository;
import com.rbac2.unified.service.fullpower.domain.auth.LoginApplicationGateway;
import com.rbac2.unified.service.fullpower.domain.auth.LoginIdentityGateway;
import com.rbac2.unified.service.port.auth.gateway.LoginAttemptGuard;
import lombok.RequiredArgsConstructor;
import org.springframework.context.annotation.Profile;
import org.springframework.stereotype.Service;

/** 按登录名装配登录账号，凭据由账号在检查限流后加载。 */
@Service
@RequiredArgsConstructor
@Profile("fullpower")
public class LoginCatalogService {
  private final LoginAccountRepository accounts;
  private final LoginApplicationGateway applications;
  private final LoginIdentityGateway identity;
  private final LoginAttemptGuard attempts;

  /** 为本次登录装配账号仓储、应用目录和共享安全能力。 */
  public LoginAccount account(String username) {
    return new LoginAccount(username, accounts, applications, identity, attempts);
  }
}
