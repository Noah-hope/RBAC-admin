package com.rbac2.unified.api.auth;

import com.rbac2.unified.api.auth.dto.LoginDTO;
import com.rbac2.unified.api.auth.vo.LoginVO;
import com.rbac2.unified.service.port.auth.SessionUseCase;
import com.rbac2.unified.service.port.auth.command.LoginCommand;
import com.rbac2.unified.service.port.auth.result.LoginResult;
import com.rbac2.unified.api.shared.request.BearerToken;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

/** 身份认证与接入应用查询入口。 */
@RestController
@RequiredArgsConstructor
public class SessionController {
  private final SessionUseCase useCase;

  /** 登录指定应用。 */
  @PostMapping("/auth/login")
  public LoginVO login(
      @Valid
      @RequestBody
      LoginDTO input) {
    LoginCommand command = AuthApiMapper.toCommand(input);
    LoginResult result = useCase.login(command);
    return AuthApiMapper.toVO(result);
  }

  /** 退出当前会话。 */
  @PostMapping("/auth/logout")
  @ResponseStatus(HttpStatus.NO_CONTENT)
  public void logout(HttpServletRequest request) {
    String token = BearerToken.require(request);
    useCase.logout(token);
  }
}
