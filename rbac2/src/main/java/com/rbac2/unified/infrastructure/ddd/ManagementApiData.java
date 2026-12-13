package com.rbac2.unified.infrastructure.ddd;

import com.rbac2.unified.infrastructure.persistence.entity.Api;
import com.rbac2.unified.infrastructure.persistence.entity.ApiPermission;
import com.rbac2.unified.infrastructure.persistence.mapper.ApiMapper;
import com.rbac2.unified.infrastructure.persistence.mapper.ApiPermissionMapper;
import com.rbac2.unified.service.ddd.domain.permission.ManagementApi;
import com.rbac2.unified.service.ddd.domain.permission.ManagementApiRepository;
import java.util.Optional;
import lombok.RequiredArgsConstructor;
import org.springframework.context.annotation.Profile;
import org.springframework.stereotype.Component;
import static java.util.stream.Collectors.toSet;

/** 管理接口仓储的 JPA 实现：一个管理接口对应 sys_api 的一行及其 sys_api_permission 关联。 */
@Component
@Profile("ddd")
@RequiredArgsConstructor
public class ManagementApiData implements ManagementApiRepository {
  private final ApiMapper apis;
  private final ApiPermissionMapper links;

  /** 按应用编码、HTTP 方法和路径查找管理接口，并带上访问它需要的权限 ID。 */
  public Optional<ManagementApi> findByRoute(String applicationCode, String httpMethod, String path) {
    return apis.findRoute(applicationCode, httpMethod, path)
        .map(api -> toDomain(applicationCode, api));
  }

  /** 按应用编码和操作标识查找管理接口，并带上访问它需要的权限 ID。 */
  public Optional<ManagementApi> findByOperationId(String applicationCode, String operationId) {
    return apis.findOperation(applicationCode, operationId)
        .map(api -> toDomain(applicationCode, api));
  }

  /** 用接口行和它的权限关联重建领域对象。 */
  private ManagementApi toDomain(String applicationCode, Api api) {
    return new ManagementApi(
        api.getId(),
        applicationCode,
        api.getOperationId(),
        links.findByApiId(api.getId()).stream()
            .map(ApiPermission::getPermissionId)
            .collect(toSet()));
  }
}
