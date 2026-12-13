package com.rbac2.unified.service.fullpower.domain.repository;

import com.rbac2.unified.service.fullpower.domain.model.BusinessApplication;
import com.rbac2.unified.service.fullpower.domain.model.BusinessApplication.Route;
import com.rbac2.unified.service.fullpower.domain.model.DomainPage;
import com.rbac2.unified.service.fullpower.domain.model.PermissionDefinition;
import java.util.List;
import java.util.Optional;

/** 应用及其权限配置的持久化端口。 */
public interface ApplicationRepository {
  /** 按标识升序分页加载应用。 */
  DomainPage<BusinessApplication> list(int page, int pageSize);

  /** 按标识还原应用。 */
  Optional<BusinessApplication> find(long id);

  /** 保存应用资料和角色码配置。 */
  BusinessApplication save(BusinessApplication state);

  /** 一次读取应用权限和接口关联。 */
  List<PermissionDefinition> permissions(long app);

  /** 保存权限基本资料。 */
  PermissionDefinition savePermission(PermissionDefinition permission);

  /** 加载关联接口及其全部权限。 */
  List<Route> routes(long permission);

  /** 核对接口是否全部属于指定应用。 */
  boolean containsRoutes(long app, List<Long> ids);

  /** 按差异更新权限与接口的关联。 */
  void replaceRoutes(long permission, List<Long> ids);

  /** 为总管理员补齐权限中心新增权限。 */
  void grantToTotalAdministrator(long permission);

}
