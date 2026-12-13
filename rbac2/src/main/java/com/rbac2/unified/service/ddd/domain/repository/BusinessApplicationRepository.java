package com.rbac2.unified.service.ddd.domain.repository;

import com.rbac2.unified.service.ddd.domain.model.BusinessApplication;
import com.rbac2.unified.service.ddd.domain.model.DomainPage;
import java.util.List;
import java.util.Optional;

/** BusinessApplication 聚合及其领域视图的仓储端口。 */
public interface BusinessApplicationRepository {
  /** 按应用编码查找应用。 */
  Optional<BusinessApplication> findByCode(String code);

  /** 按 ID 查找应用。 */
  Optional<BusinessApplication> findById(long id);

  /** 按 ID 升序读取全部应用。 */
  List<BusinessApplication> findAll();

  /** 按 ID 升序分页查询应用，页码从 1 开始。 */
  DomainPage<BusinessApplication> findPage(int page, int pageSize);

  /**
   * 映射到数据行后保存应用，新应用回填 ID；名称或编码重复时就地翻译为业务错误。
   *
   * <p>改名时 UPDATE 在事务提交时才执行，因此用 saveAndFlush 在当前方法内触发约束检查。
   */
  void save(BusinessApplication application);

  /** 删除已确认无目录引用的应用。 */
  void delete(BusinessApplication application);
}
