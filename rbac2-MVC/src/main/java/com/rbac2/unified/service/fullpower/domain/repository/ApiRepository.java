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

  /** 保存并返回生效的聚合。 */
  Api save(Api value);

  /** 删除当前聚合。 */
  void delete(Api value);
}
