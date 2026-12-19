package com.rbac2.unified.service.fullpower.application.department;

import com.rbac2.unified.service.fullpower.domain.collaboration.DepartmentDependencies;
import com.rbac2.unified.service.fullpower.domain.model.Department;
import com.rbac2.unified.service.port.department.command.ConfigureDepartmentCommand;
import com.rbac2.unified.service.port.department.result.DepartmentResult;
import com.rbac2.unified.service.port.error.BusinessException;
import java.util.List;
import lombok.RequiredArgsConstructor;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Service;

/** 创建部门、加载部门详情并查询完整组织。 */
@Service
@RequiredArgsConstructor
@ConditionalOnProperty(name = "app.backend-strategy", havingValue = "fullpower")
public class DepartmentCatalogService {

  private final DepartmentDependencies dependencies;

  /** 查询部门详情，向调用方返回只读结果。 */
  public DepartmentResult getDepartment(Long departmentId) {
    return toResult(load(departmentId));
  }

  /** 加载部门并装配协作者。 */
  public Department load(Long departmentId) {
    return dependencies.departments().findById(departmentId)
        .orElseThrow(() -> BusinessException.notFound("部门不存在"))
        .attach(dependencies);
  }

  /** 核实上级部门存在后保存新部门。 */
  public Department createDepartment(ConfigureDepartmentCommand command) {
    Department department = Department.create(command.name(), command.parentId());
    dependencies.departments().findById(department.getParentId())
        .orElseThrow(() -> BusinessException.notFound("上级部门不存在"));
    return department.attach(dependencies).save();
  }

  /** 平铺返回完整部门树的节点。 */
  public List<DepartmentResult> listDepartments() {
    return dependencies.departments().findAll().stream().map(this::toResult).toList();
  }

  /** 映射部门节点。 */
  public DepartmentResult toResult(Department department) {
    return new DepartmentResult(department.getId(), department.getName(), department.getParentId());
  }
}
