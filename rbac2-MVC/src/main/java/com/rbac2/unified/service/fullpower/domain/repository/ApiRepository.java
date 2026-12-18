package com.rbac2.unified.service.fullpower.domain.repository;

import com.rbac2.unified.service.fullpower.domain.model.Api;
import java.util.List;
import java.util.Optional;

/** 接口聚合的存取端口。 */
public interface ApiRepository {

  /** 按标识加载。 */
  Optional<Api> findById(Long id);

  /** 加载全部聚合。 */
  List<Api> findAll();

  /** 加载指定应用的接口，供列表查询和唯一性校验使用。 */
  List<Api> findByApplicationId(Long applicationId);

  /** 按应用和接口标识定位待鉴权的接口。 */
  Optional<Api> findByApplicationIdAndOperationId(Long applicationId, String operationId);

  /** 反查关联指定权限的接口，保留各接口的完整权限集合。 */
  List<Api> findByPermissionId(Long permissionId);

  /** 保存并返回生效的聚合。 */
  Api save(Api value);

  /** 删除当前聚合。 */
  void delete(Api value);
}
