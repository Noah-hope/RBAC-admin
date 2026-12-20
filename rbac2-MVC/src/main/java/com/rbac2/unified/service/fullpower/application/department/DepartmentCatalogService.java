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

  /** 创建部门并装配协作者，由新部门校验并保存自身。 */
  public Department createDepartment(ConfigureDepartmentCommand command) {
    return Department.create(command.name(), command.parentId()).attach(dependencies).save();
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
