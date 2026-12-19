package com.rbac2.webflux.infrastructure.persistence.adapter;

import com.rbac2.webflux.infrastructure.persistence.entity.ApiEntity;
import com.rbac2.webflux.infrastructure.persistence.entity.ApiPermissionEntity;
import com.rbac2.webflux.infrastructure.persistence.repository.ApiR2dbcRepository;
import com.rbac2.webflux.service.fullpower.domain.model.Api;
import com.rbac2.webflux.service.fullpower.domain.repository.ApiRepository;
import java.util.Collection;
import java.util.Map;
import java.util.Set;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Repository;
import reactor.core.publisher.Flux;

/** 同应用接口与权限关联的只读适配器。 */
@Repository
@RequiredArgsConstructor
public class R2dbcApiRepositoryAdapter implements ApiRepository {
  private final ApiR2dbcRepository api;

  /** 保留无关联的接口，访问资格交给领域对象判断。 */
  @Override
  public Flux<Api> findByApplicationId(Long applicationId) {
    return api.findPermissions(applicationId)
        .collectMultimap(ApiPermissionEntity::apiId, ApiPermissionEntity::permissionId)
        .flatMapMany(permissionIdsByApi -> api.findByApplicationId(applicationId)
            .map(row -> restore(row, permissionIdsByApi)));
  }

  private Api restore(ApiEntity row, Map<Long, Collection<Long>> permissionIdsByApi) {
    Collection<Long> permissionIds = permissionIdsByApi.getOrDefault(row.id(), Set.of());
    return new Api(row.applicationId(), row.operationId(), Set.copyOf(permissionIds));
  }
}
