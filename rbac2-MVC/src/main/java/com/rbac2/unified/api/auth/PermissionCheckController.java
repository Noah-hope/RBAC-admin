package com.rbac2.unified.api.auth;

import com.rbac2.unified.api.auth.vo.ApiAuthorityCheckVO;
import com.rbac2.unified.api.auth.vo.ApiAuthorityListVO;
import com.rbac2.unified.api.auth.vo.IdentityCurrentUserVO;
import com.rbac2.unified.api.auth.vo.PermissionCheckVO;
import com.rbac2.unified.api.shared.request.IdentifierPatterns;
import com.rbac2.unified.service.port.auth.PermissionCheckUseCase;
import com.rbac2.unified.service.port.auth.result.IdentityCurrentUserResult;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import java.util.List;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RestController;

/** 身份认证与接入应用查询入口。 */
@RestController
@RequiredArgsConstructor
public class PermissionCheckController {
  private final PermissionCheckUseCase useCase;

  /** 获取当前身份和前端权限。 */
  @GetMapping("/auth/me")
  public IdentityCurrentUserVO getIdentityCurrentUser() {
    IdentityCurrentUserResult result = useCase.getIdentityCurrentUser();
    return AuthApiMapper.toVO(result);
  }

  /** 检查菜单或按钮权限。 */
  @GetMapping("/auth/permissions/{permission}")
  public PermissionCheckVO checkIdentityPermission(
      @PathVariable
      @Size(min = 1, max = 96, message = "permission 长度须为 {min} 至 {max} 个字符")
      @Pattern(regexp = IdentifierPatterns.PATH_IDENTIFIER, message = "权限标识格式不正确")
      String permission) {
    boolean allowed = useCase.checkIdentityPermission(permission);
    return AuthApiMapper.toVO(allowed);
  }

  /** 列出可调用的接口标识。 */
  @GetMapping("/auth/api-permissions")
  public ApiAuthorityListVO listApiAuthorities() {
    List<String> operationIds = useCase.listApiAuthorities();
    return AuthApiMapper.toVO(operationIds);
  }

  /** 检查单个接口调用权限。 */
  @GetMapping("/auth/api-permissions/{operationId}")
  public ApiAuthorityCheckVO getApiAuthority(
      @PathVariable
      @Size(min = 1, max = 128, message = "operationId 长度须为 {min} 至 {max} 个字符")
      @Pattern(regexp = IdentifierPatterns.PATH_IDENTIFIER, message = "接口标识格式不正确")
      String operationId) {
    boolean allowed = useCase.getApiAuthority(operationId);
    return AuthApiMapper.toVO(operationId, allowed);
  }
}
