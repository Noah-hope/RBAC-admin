package com.rbac2.unified.service.fullpower.domain.repository;

import com.rbac2.unified.service.fullpower.domain.model.BusinessApplication;
import java.util.List;
import java.util.Optional;

/** 接入应用聚合的存取端口。 */
public interface BusinessApplicationRepository {

  /** 按标识加载。 */
  Optional<BusinessApplication> findById(Long id);

  /** 加载全部聚合。 */
  List<BusinessApplication> findAll();

  /** 按编码加载。 */
  Optional<BusinessApplication> findByCode(String code);

  /** 检查应用下的权限。 */
  boolean hasPermissions(Long id);

  /** 检查应用下的接口。 */
  boolean hasApis(Long id);

  /** 保存并返回生效的聚合。 */
  BusinessApplication save(BusinessApplication value);

  /** 删除当前聚合。 */
  void delete(BusinessApplication value);
}
