package com.rbac2.unified.service.fullpower.domain.repository;

import com.rbac2.unified.service.fullpower.domain.model.Department;
import java.util.List;
import java.util.Optional;

/** 部门聚合的存取端口。 */
public interface DepartmentRepository {

  /** 按标识加载部门。 */
  Optional<Department> findById(Long id);

  /** 加载完整组织，供构造部门树或返回平铺节点。 */
  List<Department> findAll();

  /** 检查是否仍有用户直接归属该部门，包括停用账号。 */
  boolean hasUsers(Long departmentId);

  /** 保存部门，新增时返回已取得标识的部门。 */
  Department save(Department department);

  /** 删除已通过删除条件校验的部门。 */
  void delete(Department department);
}
