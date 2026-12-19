package com.rbac2.webflux.service.fullpower.domain.repository;

import com.rbac2.webflux.service.fullpower.domain.model.BusinessApplication;
import reactor.core.publisher.Mono;

/** 接入应用的只读仓储。 */
public interface BusinessApplicationRepository {
  /** 查找接入应用。 */
  Mono<BusinessApplication> findById(Long id);
}
