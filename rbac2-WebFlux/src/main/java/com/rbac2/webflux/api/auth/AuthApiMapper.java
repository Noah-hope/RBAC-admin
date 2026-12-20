package com.rbac2.webflux.api.auth;

import com.rbac2.webflux.api.auth.vo.ApiAuthorityCheckVO;
import com.rbac2.webflux.api.auth.vo.ApiAuthorityListVO;
import com.rbac2.webflux.api.auth.vo.IdentityCurrentUserVO;
import com.rbac2.webflux.api.auth.vo.PermissionCheckVO;
import com.rbac2.webflux.service.port.auth.result.IdentityCurrentUserResult;
import java.util.List;
import lombok.AccessLevel;
import lombok.NoArgsConstructor;

/** 高频查询响应映射，保持与 MVC 相同的 JSON 字段。 */
@NoArgsConstructor(access = AccessLevel.PRIVATE)
public final class AuthApiMapper {
  /** 投影允许返回的身份与授权字段。 */
  public static IdentityCurrentUserVO toVO(IdentityCurrentUserResult result) {
    return new IdentityCurrentUserVO(result.subject(), result.roles(), result.permissions(), result.no(), result.name());
  }

  /** 包装菜单或按钮判断。 */
  public static PermissionCheckVO toVO(boolean allowed) {
    return new PermissionCheckVO(allowed);
  }

  /** 原样返回请求中的接口标识。 */
  public static ApiAuthorityCheckVO toVO(String operationId, boolean allowed) {
    return new ApiAuthorityCheckVO(operationId, allowed);
  }

  /** 包装有序的接口列表。 */
  public static ApiAuthorityListVO toVO(List<String> operationIds) {
    return new ApiAuthorityListVO(operationIds);
  }
}
