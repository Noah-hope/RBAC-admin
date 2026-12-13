package com.rbac2.unified.service.fullpower.domain.gateway;

import com.rbac2.unified.service.fullpower.domain.model.ApplicationAdmission.Application;
import java.util.List;
import java.util.Optional;
import java.util.Set;

/** 为登录账号提供目标应用及其有效登录权。 */
public interface LoginApplicationGateway {

  /** 按登录请求中的编码查找已登记应用。 */
  Optional<Application> findByCode(String code);

  /** 返回直接分配或经有效继承得到登录权的应用。 */
  Set<Long> allowedApplicationIds(List<Long> roleIds);
}
