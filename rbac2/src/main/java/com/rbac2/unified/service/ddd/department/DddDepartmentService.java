package com.rbac2.unified.service.ddd.department;

import com.rbac2.unified.service.ddd.application.department.DepartmentApplicationService;
import com.rbac2.unified.service.ddd.application.department.DepartmentUpdateCommand;
import com.rbac2.unified.service.port.department.DepartmentUseCase;
import com.rbac2.unified.service.port.department.command.CreateDepartmentCommand;
import com.rbac2.unified.service.port.department.command.UpdateDepartmentCommand;
import com.rbac2.unified.service.port.department.result.DepartmentResult;
import com.rbac2.unified.service.port.department.result.DepartmentTreeResult;
import com.rbac2.unified.service.shared.SessionUser;
import lombok.RequiredArgsConstructor;
import org.springframework.context.annotation.Profile;
import org.springframework.stereotype.Service;
import static com.rbac2.unified.service.ddd.shared.DddBoundary.call;
import static com.rbac2.unified.service.ddd.shared.DddBoundary.operator;
import static com.rbac2.unified.service.ddd.shared.DddResponses.department;
import static com.rbac2.unified.service.ddd.shared.DddResponses.departmentTree;

/** 接入 DDD 业务用例，保持 DepartmentUseCase 的共用接口契约。 */
@Service
@Profile("ddd")
@RequiredArgsConstructor
public class DddDepartmentService implements DepartmentUseCase {

  private final DepartmentApplicationService departments;

  /** {@inheritDoc} */
  @Override
  public DepartmentTreeResult listTree(SessionUser actor) {
    return call(() -> departmentTree(departments.tree(operator(actor))));
  }

  /** {@inheritDoc} */
  @Override
  public DepartmentResult create(SessionUser actor, CreateDepartmentCommand request) {
    return call(() -> department(departments.create(operator(actor), request.getName(), request.getParentId())));
  }

  /** {@inheritDoc} */
  @Override
  public DepartmentResult update(SessionUser actor, long id, UpdateDepartmentCommand request) {
    DepartmentUpdateCommand command =
        new DepartmentUpdateCommand(
            request.getName(),
            request.isParentProvided(),
            request.getParentId());
    return call(() -> department(departments.update(operator(actor), id, command)));
  }
}
