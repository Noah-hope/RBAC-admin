package com.rbac2.unified.api.auth;

import com.rbac2.unified.api.auth.dto.LoginDTO;
import com.rbac2.unified.api.auth.vo.ApiAuthorityCheckVO;
import com.rbac2.unified.api.auth.vo.ApiAuthorityListVO;
import com.rbac2.unified.api.auth.vo.IdentityCurrentUserVO;
import com.rbac2.unified.api.auth.vo.IdentityDepartmentUserVO;
import com.rbac2.unified.api.auth.vo.IdentityDepartmentVO;
import com.rbac2.unified.api.auth.vo.IdentityUserVO;
import com.rbac2.unified.api.auth.vo.LoginVO;
import com.rbac2.unified.api.auth.vo.PermissionCheckVO;
import com.rbac2.unified.service.port.auth.command.LoginCommand;
import com.rbac2.unified.service.port.auth.query.ListIdentityDepartmentUsersQuery;
import com.rbac2.unified.service.port.auth.query.ListIdentityDepartmentsQuery;
import com.rbac2.unified.service.port.auth.result.IdentityCurrentUserResult;
import com.rbac2.unified.service.port.auth.result.IdentityDepartmentResult;
import com.rbac2.unified.service.port.auth.result.IdentityDepartmentUserResult;
import com.rbac2.unified.service.port.auth.result.IdentityUserResult;
import com.rbac2.unified.service.port.auth.result.LoginResult;
import java.util.List;
import lombok.AccessLevel;
import lombok.NoArgsConstructor;

/** 身份认证与目录模块的请求与响应映射。 */
@NoArgsConstructor(access = AccessLevel.PRIVATE)
public final class AuthApiMapper {

  /** 组装查询条件。 */
  public static ListIdentityDepartmentsQuery toListIdentityDepartmentsQuery(
      Long parentId, String keyword, long page, int pageSize) {
    return new ListIdentityDepartmentsQuery(parentId, keyword, page, pageSize);
  }

  /** 组装查询条件。 */
  public static ListIdentityDepartmentUsersQuery toListIdentityDepartmentUsersQuery(
      String keyword, long page, int pageSize) {
    return new ListIdentityDepartmentUsersQuery(keyword, page, pageSize);
  }

  /** 构造权限检查结果。 */
  public static PermissionCheckVO toVO(boolean allowed) {
    return new PermissionCheckVO(allowed);
  }

  /** 构造接口鉴权结果。 */
  public static ApiAuthorityCheckVO toVO(String operationId, boolean allowed) {
    return new ApiAuthorityCheckVO(operationId, allowed);
  }

  /** 构造可访问接口列表。 */
  public static ApiAuthorityListVO toVO(List<String> operationIds) {
    return new ApiAuthorityListVO(operationIds);
  }

  /** 将请求转换为登录命令。 */
  public static LoginCommand toCommand(LoginDTO input) {
    return new LoginCommand(
        input.username(), input.password(), input.systems().getFirst());
  }

  /** 将用例结果转换为响应。 */
  public static IdentityCurrentUserVO toVO(IdentityCurrentUserResult result) {
    return new IdentityCurrentUserVO(
        result.subject(),
        result.roles(),
        result.permissions(),
        result.no(),
        result.name());
  }

  /** 将用例结果转换为响应。 */
  public static IdentityDepartmentUserVO toVO(IdentityDepartmentUserResult result) {
    return new IdentityDepartmentUserVO(
        result.userId(),
        result.no(),
        result.name(),
        result.departmentId(),
        result.departmentName());
  }

  /** 将用例结果转换为响应。 */
  public static IdentityDepartmentVO toVO(IdentityDepartmentResult result) {
    return new IdentityDepartmentVO(
        result.id(),
        result.code(),
        result.name(),
        result.parentId(),
        result.hasChildren());
  }

  /** 将用例结果转换为响应。 */
  public static IdentityUserVO toVO(IdentityUserResult result) {
    return new IdentityUserVO(
        result.userId(),
        result.no(),
        result.name());
  }

  /** 将用例结果转换为响应。 */
  public static LoginVO toVO(LoginResult result) {
    return new LoginVO(
        result.accessToken(),
        result.tokenType(),
        result.expiresIn());
  }
}
