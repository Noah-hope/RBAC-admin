package com.rbac2.unified.service.ddd.domain.repository;

import com.rbac2.unified.service.ddd.domain.model.Api;
import com.rbac2.unified.service.ddd.domain.model.DomainPage;
import java.util.Collection;
import java.util.List;
import java.util.Optional;

/** Api 聚合及其领域视图的仓储端口。 */
public interface ApiRepository {
  /** 读取指定应用下的接口登记。 */
  Optional<Api> findInApplication(long applicationId, long id);

  /** 按 ID 批量读取接口登记，结果按 ID 升序。 */
  List<Api> findAllById(Collection<Long> ids);

  /** 按关键字分页查询应用下的接口，页码从 1 开始。 */
  DomainPage<Api> search(long applicationId, String keyword, int page, int pageSize);

  /**
   * 映射到数据行后保存接口，新登记回填 ID；operationId 或路由重复时就地翻译为业务错误。
   *
   * <p>修改资料时 UPDATE 在事务提交时才执行，因此用 saveAndFlush 在当前方法内触发约束检查。
   */
  void save(Api api);

  /** 删除接口登记行。 */
  void delete(Api api);

  /** 读取指定应用的完整接口目录。 */
  List<Api> findByApplication(long applicationId);
}
