package com.rbac2.unified.service.ddd.application.department;

import com.rbac2.unified.service.ddd.domain.model.Department;
import com.rbac2.unified.service.ddd.domain.model.DepartmentTree;
import com.rbac2.unified.service.ddd.domain.repository.DepartmentRepository;
import com.rbac2.unified.service.port.common.Authorization;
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
public class DepartmentApplicationService implements DepartmentUseCase {

  private final DepartmentRepository departmentRepository;
  private final Authorization authorization;

  /** 平铺返回完整部门树的节点。 */
  @Override
  public List<DepartmentResult> listDepartments() {
    requireAccess("listDepartments", "无权查询部门树");
    return departmentRepository.findAll().stream().map(this::toResult).toList();
  }

  /** 在指定上级下创建部门，返回保存后取得的部门标识。 */
  @Override
  @Transactional
  public DepartmentResult createDepartment(ConfigureDepartmentCommand command) {
    requireAccess("createDepartment", "无权新增部门");
    Department department = Department.create(command.name(), command.parentId(), loadTree());
    return toResult(departmentRepository.save(department));
  }

  /** 查询指定部门的详情。 */
  @Override
  public DepartmentResult getDepartment(Long departmentId) {
    requireAccess("getDepartment", "无权查询部门详情");
    return toResult(requireDepartment(departmentId));
  }

  /** 修改部门名称，仅在上级变化时加载部门树并调整归属。 */
  @Override
  @Transactional
  public DepartmentResult updateDepartment(Long departmentId, ConfigureDepartmentCommand command) {
    requireAccess("updateDepartment", "无权修改部门");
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
    requireAccess("deleteDepartment", "无权删除部门");
    Department department = requireDepartment(departmentId);
    department.requireDeletable(loadTree(), departmentRepository.hasUsers(departmentId));
    departmentRepository.delete(department);
  }

  /** 在读取部门数据前检查当前操作的访问权限。 */
  private void requireAccess(String operationId, String message) {
    if (!authorization.canAccessApi(operationId)) {
      throw BusinessException.forbidden(message);
    }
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
