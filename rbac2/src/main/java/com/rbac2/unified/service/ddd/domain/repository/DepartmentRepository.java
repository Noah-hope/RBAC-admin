package com.rbac2.unified.service.ddd.domain.repository;

import com.rbac2.unified.service.ddd.domain.model.Department;
import com.rbac2.unified.service.ddd.domain.model.DepartmentTree;
import java.util.Optional;

/** Department 聚合及其领域视图的仓储端口。 */
public interface DepartmentRepository {
  /** 按 ID 读取部门。 */
  Optional<Department> findById(long id);

  /** 一次读取全部部门构建部门树。 */
  DepartmentTree loadTree();

  /** 把部门映射到持久化对象后保存；新部门回填数据库生成的 ID。 */
  void save(Department department);
}
