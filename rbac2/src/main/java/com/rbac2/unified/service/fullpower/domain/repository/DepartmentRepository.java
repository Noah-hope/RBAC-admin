package com.rbac2.unified.service.fullpower.domain.repository;

import com.rbac2.unified.service.fullpower.domain.model.Department;
import java.util.List;
import java.util.Optional;

/** 组织目录的部门仓储。 */
public interface DepartmentRepository {
  /** 按标识加载部门。 */
  Optional<Department> find(long id);

  /** 按 ID 升序加载组织快照。 */
  List<Department> findAll();

  /** 保存部门并返回生效的状态。 */
  Department save(Department department);
}
