package com.rbac2.unified.service.fullpower.application.department;

import com.rbac2.unified.service.fullpower.domain.department.DepartmentDirectory.Change;
import com.rbac2.unified.service.fullpower.domain.department.DepartmentDirectory.Node;
import com.rbac2.unified.service.fullpower.domain.department.DepartmentRepository.Department;
import com.rbac2.unified.service.port.audit.gateway.OperationLogWriter;
import com.rbac2.unified.service.port.audit.gateway.OperationLogWriter.Target;
import com.rbac2.unified.service.port.department.DepartmentUseCase;
import com.rbac2.unified.service.port.department.command.CreateDepartmentCommand;
import com.rbac2.unified.service.port.department.command.UpdateDepartmentCommand;
import com.rbac2.unified.service.port.department.result.DepartmentNodeResult;
import com.rbac2.unified.service.port.department.result.DepartmentResult;
import com.rbac2.unified.service.port.department.result.DepartmentTreeResult;
import com.rbac2.unified.service.shared.SessionUser;
import lombok.RequiredArgsConstructor;
import org.springframework.context.annotation.Primary;
import org.springframework.context.annotation.Profile;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** 部门事务入口，装配目录并把领域结果写入共享契约。 */
@Service
@Profile("fullpower")
@Primary
@RequiredArgsConstructor
public class FullPowerDepartmentService implements DepartmentUseCase {
  private final DepartmentCatalogService catalog;
  private final OperationLogWriter audit;

  /** 查询可见的部门树。 */
  @Override
  @Transactional(readOnly = true)
  public DepartmentTreeResult listTree(SessionUser actor) {
    return new DepartmentTreeResult(catalog.directory().tree(actor).stream().map(this::node).toList());
  }

  /** 新增部门，与成功审计一起提交。 */
  @Override
  @Transactional
  public DepartmentResult create(SessionUser actor, CreateDepartmentCommand input) {
    return result(actor, "新增部门", catalog.directory().create(actor, input.getName(), input.getParentId()));
  }

  /** 修改组织结构时保留变更的实际内容。 */
  @Override
  @Transactional
  public DepartmentResult update(SessionUser actor, long id, UpdateDepartmentCommand input) {
    Change change = catalog.directory().update(actor, id, input.getName(), input.isParentProvided(), input.getParentId());
    return result(actor, "修改部门", change);
  }

  private DepartmentNodeResult node(Node node) {
    Department department = node.department();
    return new DepartmentNodeResult(department.id(), department.name(), department.parentId(),
        node.children().stream().map(this::node).toList());
  }

  private DepartmentResult result(SessionUser actor, String action, Change change) {
    Department department = change.department();
    if (change.detail() != null) {
      audit.recordGlobal(actor, action, change.detail(), new Target("DEPARTMENT", department.id(), department.name()));
    }
    return new DepartmentResult(department.id(), department.name(), department.parentId());
  }
}
