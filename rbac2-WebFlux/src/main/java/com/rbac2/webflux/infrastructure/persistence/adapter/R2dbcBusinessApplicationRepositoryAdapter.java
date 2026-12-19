package com.rbac2.webflux.infrastructure.persistence.adapter;

import com.rbac2.webflux.infrastructure.persistence.repository.ApplicationR2dbcRepository;
import com.rbac2.webflux.service.fullpower.domain.model.BusinessApplication;
import com.rbac2.webflux.service.fullpower.domain.repository.BusinessApplicationRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Repository;
import reactor.core.publisher.Mono;

/** 接入应用查询适配器。 */
@Repository
@RequiredArgsConstructor
public class R2dbcBusinessApplicationRepositoryAdapter implements BusinessApplicationRepository {
  private final ApplicationR2dbcRepository application;

  /** 加载登录时绑定的应用，保留当前状态。 */
  @Override
  public Mono<BusinessApplication> findById(Long id) {
    return application.findById(id).map(row -> new BusinessApplication(row.id(), row.code(), row.status()));
  }
}
