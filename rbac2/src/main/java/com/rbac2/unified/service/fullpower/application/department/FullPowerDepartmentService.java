package com.rbac2.unified.service.fullpower.application.department;

import com.rbac2.unified.service.fullpower.domain.model.Department;
import com.rbac2.unified.service.port.department.DepartmentUseCase;
import com.rbac2.unified.service.port.department.command.CreateDepartmentCommand;
import com.rbac2.unified.service.port.department.command.UpdateDepartmentCommand;
import com.rbac2.unified.service.port.department.result.DepartmentResult;
import com.rbac2.unified.service.port.department.result.DepartmentTreeResult;
import com.rbac2.unified.service.shared.SessionUser;
import lombok.RequiredArgsConstructor;
import org.springframework.context.annotation.Primary;
import org.springframework.context.annotation.Profile;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** 部门事务入口，将目录返回的组织信息映射为共享结果。 */
@Service
@Profile("fullpower")
@Primary
@RequiredArgsConstructor
public class FullPowerDepartmentService implements DepartmentUseCase {
  private final DepartmentCatalogService catalog;

  /** 查询可见的部门树。 */
  @Override
  @Transactional(readOnly = true)
  public DepartmentTreeResult listTree(SessionUser actor) {
    return catalog.toResult(catalog.directory().tree(actor));
  }

  /** 新增部门，与成功审计一起提交。 */
  @Override
  @Transactional
  public DepartmentResult create(SessionUser actor, CreateDepartmentCommand input) {
    return catalog.toResult(catalog.draft(input.getName(), input.getParentId()).register(actor));
  }

  /** 修改组织结构时保留变更的实际内容。 */
  @Override
  @Transactional
  public DepartmentResult update(SessionUser actor, long id, UpdateDepartmentCommand input) {
    Department.requireManagement(actor);
    return catalog.toResult(catalog.load(id).update(actor, input.getName(), input.isParentProvided(), input.getParentId()));
  }
}
