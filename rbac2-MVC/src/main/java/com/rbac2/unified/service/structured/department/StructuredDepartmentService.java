package com.rbac2.unified.service.structured.department;

import com.rbac2.unified.infrastructure.persistence.entity.DepartmentEntity;
import com.rbac2.unified.infrastructure.persistence.repository.DepartmentJpaRepository;
import com.rbac2.unified.infrastructure.persistence.repository.UserJpaRepository;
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

/** 结构化部门服务，直接通过共享 JPA 仓储维护部门树。 */
@Service
@Transactional(readOnly = true)
@RequiredArgsConstructor
@ConditionalOnProperty(name = "app.backend-strategy", havingValue = "structured", matchIfMissing = true)
public class StructuredDepartmentService implements DepartmentUseCase {

  private final DepartmentJpaRepository departmentRepository;
  private final UserJpaRepository userRepository;
  private final Authorization authorization;

  @Override
  public List<DepartmentResult> listDepartments() {
    if (!authorization.canAccessApi("listDepartments")) {
      throw BusinessException.forbidden("无权查询部门树");
    }
    return departmentRepository.findAll().stream().map(this::toResult).toList();
  }

  @Override
  @Transactional
  public DepartmentResult createDepartment(ConfigureDepartmentCommand command) {
    if (!authorization.canAccessApi("createDepartment")) {
      throw BusinessException.forbidden("无权新增部门");
    }
    if (command.parentId() == null) {
      throw BusinessException.conflict("不能创建第二个根部门");
    }
    requireDepartment(command.parentId());
    DepartmentEntity department = new DepartmentEntity();
    department.setName(command.name());
    department.setParentId(command.parentId());
    return toResult(departmentRepository.save(department));
  }

  @Override
  public DepartmentResult getDepartment(Long departmentId) {
    if (!authorization.canAccessApi("getDepartment")) {
      throw BusinessException.forbidden("无权查询部门详情");
    }
    return toResult(requireDepartment(departmentId));
  }

  @Override
  @Transactional
  public DepartmentResult updateDepartment(Long departmentId, ConfigureDepartmentCommand command) {
    if (!authorization.canAccessApi("updateDepartment")) {
      throw BusinessException.forbidden("无权修改部门");
    }
    DepartmentEntity department = requireDepartment(departmentId);
    if (!Objects.equals(department.getParentId(), command.parentId())) {
      requireValidMove(department, command.parentId());
      department.setParentId(command.parentId());
    }
    department.setName(command.name());
    return toResult(departmentRepository.save(department));
  }

  @Override
  @Transactional
  public void deleteDepartment(Long departmentId) {
    if (!authorization.canAccessApi("deleteDepartment")) {
      throw BusinessException.forbidden("无权删除部门");
    }
    DepartmentEntity department = requireDepartment(departmentId);
    if (department.getParentId() == null) {
      throw BusinessException.conflict("根部门不能删除");
    }
    if (departmentRepository.existsByParentId(departmentId)) {
      throw BusinessException.conflict("请先调整下级部门");
    }
    if (userRepository.existsByDepartmentId(departmentId)) {
      throw BusinessException.conflict("请先调出部门所属用户");
    }
    departmentRepository.delete(department);
  }

  /** 从新上级向根追溯，路径经过当前部门就会形成环。 */
  private void requireValidMove(DepartmentEntity department, Long parentId) {
    if (department.getParentId() == null) {
      throw BusinessException.conflict("根部门不能设置上级");
    }
    if (parentId == null) {
      throw BusinessException.conflict("非根部门必须指定上级");
    }
    for (Long current = parentId; current != null; current = requireDepartment(current).getParentId()) {
      if (current.equals(department.getId())) {
        throw BusinessException.conflict("上级不能是部门自身或其下级");
      }
    }
  }

  // Service 私有方法，非业务方法，不参与事项方式比较


  /** 因为有多处复用，所以编写一个私有方法，避免异常处理代码重复写多次 */
  private DepartmentEntity requireDepartment(Long id) {
    return departmentRepository.findById(id)
        .orElseThrow(() -> BusinessException.notFound("部门不存在"));
  }

  private DepartmentResult toResult(DepartmentEntity department) {
    return new DepartmentResult(department.getId(), department.getName(), department.getParentId());
  }
}
