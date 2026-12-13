package com.rbac2.unified.service.fullpower.domain.repository;

import com.rbac2.unified.service.fullpower.domain.model.Api;
import com.rbac2.unified.service.fullpower.domain.model.Api.Listing;
import java.util.List;
import java.util.Optional;

/** 接口登记的持久化及权限关联端口。 */
public interface ApiRepository {

  /** 判断登记所属的应用是否存在。 */
  boolean applicationExists(long app);

  /** 查找指定应用下的接口。 */
  Optional<Api> find(long app, long id);

  /** 查询应用登记及其权限关联。 */
  Listing list(long app, String keyword, int page, int pageSize);

  /** 保存接口登记。 */
  Api save(Api state);

  /** 查询当前关联到接口的权限。 */
  List<Long> permissionIds(long apiId);

  /** 移除接口的权限关联，保留权限记录。 */
  void detachPermissions(long id);

  /** 删除接口登记。 */
  void delete(long id);
}
