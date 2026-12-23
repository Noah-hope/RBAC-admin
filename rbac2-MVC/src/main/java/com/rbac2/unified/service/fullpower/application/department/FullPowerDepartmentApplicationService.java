package com.rbac2.unified.service.fullpower.application.department;

import com.rbac2.unified.service.fullpower.domain.model.Department;
import com.rbac2.unified.service.port.department.DepartmentUseCase;
import com.rbac2.unified.service.port.department.command.ConfigureDepartmentCommand;
import com.rbac2.unified.service.port.department.result.DepartmentResult;
import java.util.List;
import lombok.RequiredArgsConstructor;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** 部门用例的事务入口，组织关系变更由部门完成。 */
@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
@ConditionalOnProperty(name = "app.backend-strategy", havingValue = "fullpower")
public class FullPowerDepartmentApplicationService implements DepartmentUseCase {

  private final DepartmentCatalogService catalog;

  /** 平铺返回完整部门树的节点。 */
  @Override
  public List<DepartmentResult> listDepartments() {
    return catalog.listDepartments();
  }

  /** 在指定上级下创建部门，返回保存后取得的部门标识。 */
  @Override
  @Transactional
  public DepartmentResult createDepartment(ConfigureDepartmentCommand command) {
    return catalog.toResult(catalog.createDepartment(command));
  }

  /** 查询指定部门的详情。 */
  @Override
  public DepartmentResult getDepartment(Long departmentId) {
    return catalog.getDepartment(departmentId);
  }

  /** 【GRASP 13.3 控制器】应用服务通过目录取得部门，将迁移、改名和保存交给部门对象，再由目录转换结果。 */
  @Override
  @Transactional
  public DepartmentResult updateDepartment(Long departmentId, ConfigureDepartmentCommand command) {
    Department department = catalog.load(departmentId);
    return catalog.toResult(department.update(command.name(), command.parentId()));
  }

  /** 由部门检查下级和用户归属后删除。 */
  @Override
  @Transactional
  public void deleteDepartment(Long departmentId) {
    catalog.load(departmentId).delete();
  }
}
