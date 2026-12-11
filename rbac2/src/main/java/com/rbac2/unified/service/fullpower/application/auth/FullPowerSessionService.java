package com.rbac2.unified.service.fullpower.application.auth;

import com.rbac2.unified.service.fullpower.domain.auth.LoginAccount.AccessToken;
import com.rbac2.unified.service.port.auth.SessionUseCase;
import com.rbac2.unified.service.port.auth.command.SignInCommand;
import com.rbac2.unified.service.port.auth.result.LoginResult;
import java.util.List;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Primary;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** FullPower 登录事务入口，与当前 Profile 共用会话读取和注销。 */
@Service
@Primary
@ConditionalOnProperty(name = "rbac.auth.fullpower.enabled", havingValue = "true")
public class FullPowerSessionService implements SessionUseCase {
  private final SessionUseCase baseline;
  private final LoginCatalogService catalog;

  /** 组装登录目录及当前 Profile 的会话入口。 */
  public FullPowerSessionService(
      @Qualifier("baseSessionUseCase")
      SessionUseCase baseline,
      LoginCatalogService catalog) {
    this.baseline = baseline;
    this.catalog = catalog;
  }

  /** 在一个事务内更新旧密码摘要并登记新会话。 */
  @Override
  @Transactional
  public LoginResult login(SignInCommand request, String address) {
    AccessToken token = catalog.login(request, address);
    return new LoginResult(token.value(), "Bearer", token.expiresIn());
  }

  /** 由当前 Profile 校验两种实现签发的令牌。 */
  @Override
  public AuthenticatedSession authenticate(String token) {
    return baseline.authenticate(token);
  }

  /** 由当前 Profile 撤销指定会话。 */
  @Override
  public void logout(String token) {
    baseline.logout(token);
  }

  /** 由当前 Profile 解析令牌目标应用。 */
  @Override
  public String applicationContext(List<String> audience, String applicationCode) {
    return baseline.applicationContext(audience, applicationCode);
  }
}
