package com.rbac2.unified.service.fullpower.domain.repository;

import com.rbac2.unified.service.fullpower.domain.model.Permission;
import java.util.List;
import java.util.Optional;

/** 权限聚合的存取端口。 */
public interface PermissionRepository {

  /** 按标识加载。 */
  Optional<Permission> findById(Long id);

  /** 加载全部聚合。 */
  List<Permission> findAll();

  /** 查询指定应用下的全部权限，包含已停用的权限。 */
  List<Permission> findByApplicationId(Long applicationId);

  /** 按应用和应用内唯一的权限标识查询。 */
  Optional<Permission> findByApplicationIdAndCode(Long applicationId, String code);

  /** 检查角色引用。 */
  boolean hasRoles(Long id);

  /** 检查接口关联。 */
  boolean hasApis(Long id);

  /** 检查所属按钮。 */
  boolean hasButtons(Long id);

  /** 保存并返回生效的聚合。 */
  Permission save(Permission value);

  /** 删除当前聚合。 */
  void delete(Permission value);
}
