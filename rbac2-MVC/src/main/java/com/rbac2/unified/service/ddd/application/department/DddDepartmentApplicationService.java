package com.rbac2.unified.service.ddd.application.department;

import com.rbac2.unified.service.ddd.domain.model.Department;
import com.rbac2.unified.service.ddd.domain.model.DepartmentTree;
import com.rbac2.unified.service.ddd.domain.repository.DepartmentRepository;
import com.rbac2.unified.service.port.department.DepartmentUsageGateway;
import com.rbac2.unified.service.port.department.DepartmentUseCase;
import com.rbac2.unified.service.port.department.command.ConfigureDepartmentCommand;
import com.rbac2.unified.service.port.department.result.DepartmentResult;
import com.rbac2.unified.service.port.error.BusinessException;
import java.util.List;
import java.util.Objects;
import lombok.RequiredArgsConstructor;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** DDD 部门应用服务，协调部门聚合、组织树和领域仓储。 */
@Service
@Transactional(readOnly = true)
@RequiredArgsConstructor
@ConditionalOnProperty(name = "app.backend-strategy", havingValue = "ddd")
public class DddDepartmentApplicationService implements DepartmentUseCase {

  private final DepartmentRepository departmentRepository;
  private final DepartmentUsageGateway usageGateway;

  /** 平铺返回完整部门树的节点。 */
  @Override
  public List<DepartmentResult> listDepartments() {
    return departmentRepository.findAll().stream().map(this::toResult).toList();
  }

  /** 在指定上级下创建部门，返回保存后取得的部门标识。 */
  @Override
  @Transactional
  public DepartmentResult createDepartment(ConfigureDepartmentCommand command) {
    Department department = Department.create(command.name(), command.parentId(), loadTree());
    return toResult(departmentRepository.save(department));
  }

  /** 查询指定部门的详情。 */
  @Override
  public DepartmentResult getDepartment(Long departmentId) {
    return toResult(requireDepartment(departmentId));
  }

  /** 修改部门名称，仅在上级变化时加载部门树并调整归属。 */
  @Override
  @Transactional
  public DepartmentResult updateDepartment(Long departmentId, ConfigureDepartmentCommand command) {
    Department department = requireDepartment(departmentId);
    if (!Objects.equals(department.getParentId(), command.parentId())) {
      department.moveUnder(command.parentId(), loadTree());
    }
    department.rename(command.name());
    return toResult(departmentRepository.save(department));
  }

  /** 提供部门树和用户归属情况，由部门判断能否删除。 */
  @Override
  @Transactional
  public void deleteDepartment(Long departmentId) {
    Department department = requireDepartment(departmentId);
    department.requireDeletable(loadTree(), usageGateway.hasUsers(departmentId));
    departmentRepository.delete(department);
  }

  /** 加载本次操作使用的组织快照。 */
  private DepartmentTree loadTree() {
    return new DepartmentTree(departmentRepository.findAll());
  }

  /** 加载目标部门，缺失时返回统一的业务错误。 */
  private Department requireDepartment(Long departmentId) {
    return departmentRepository.findById(departmentId)
        .orElseThrow(() -> BusinessException.notFound("部门不存在"));
  }

  private DepartmentResult toResult(Department department) {
    return new DepartmentResult(department.getId(), department.getName(), department.getParentId());
  }
}
