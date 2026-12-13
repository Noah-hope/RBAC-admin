package com.rbac2.unified.service.fullpower.domain.gateway;

import com.rbac2.unified.service.fullpower.domain.model.AccountAuthorization.Account;
import java.util.Optional;
import java.util.Set;

/** 授权详情需要的组织用户资料和直接角色。 */
public interface AuthorizationAccountGateway {

  /** 查询组织归属，用于保护详情读取。 */
  Optional<Long> department(long id);

  /** 在完成范围校验后读取已校验的用户资料。 */
  Account account(long id);

  /** 校验并返回包括管理角色在内的直接分配。 */
  Set<Long> directRoles(long id);
}
