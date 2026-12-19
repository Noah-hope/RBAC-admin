package com.rbac2.webflux.service.fullpower.domain.repository;

import com.rbac2.webflux.service.fullpower.domain.model.Api;
import reactor.core.publisher.Flux;

/** 应用登记的接口及关联权限的只读仓储。 */
public interface ApiRepository {
  /** 查找应用登记的接口及关联权限。 */
  Flux<Api> findByApplicationId(Long applicationId);
}
