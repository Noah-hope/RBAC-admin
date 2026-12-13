package com.rbac2.unified.service.ddd.domain.repository;

import com.rbac2.unified.service.ddd.domain.model.ManagementApi;
import java.util.Optional;

/** ManagementApi 聚合及其领域视图的仓储端口。 */
public interface ManagementApiRepository {
  /** 按应用编码、HTTP 方法和路径查找管理接口，并带上访问它需要的权限 ID。 */
  Optional<ManagementApi> findByRoute(String applicationCode, String httpMethod, String path);

  /** 按应用编码和操作标识查找管理接口，并带上访问它需要的权限 ID。 */
  Optional<ManagementApi> findByOperationId(String applicationCode, String operationId);
}
