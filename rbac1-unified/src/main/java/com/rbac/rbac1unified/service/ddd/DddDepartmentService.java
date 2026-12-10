package com.rbac.rbac1unified.service.ddd;

import static com.rbac.rbac1unified.service.ddd.DddBoundary.call;
import static com.rbac.rbac1unified.service.ddd.DddBoundary.operator;
import static com.rbac.rbac1unified.service.ddd.DddResponses.department;
import static com.rbac.rbac1unified.service.ddd.DddResponses.departmentTree;

import com.rbac.rbac1unified.dto.DepartmentDTO;
import com.rbac.rbac1unified.dto.DepartmentUpdateDTO;
import com.rbac.rbac1unified.service.DepartmentService;
import com.rbac.rbac1unified.service.SessionUser;
import com.rbac.rbac1unified.service.ddd.application.department.DepartmentApplicationService;
import com.rbac.rbac1unified.service.ddd.application.department.DepartmentUpdateCommand;
import com.rbac.rbac1unified.vo.DepartmentTreeVO;
import com.rbac.rbac1unified.vo.DepartmentVO;
import lombok.RequiredArgsConstructor;
import org.springframework.context.annotation.Profile;
import org.springframework.stereotype.Service;

/** 接入 DDD 业务用例，保持 DepartmentService 的共用接口契约。 */
@Service
@Profile("ddd")
@RequiredArgsConstructor
public class DddDepartmentService implements DepartmentService {

  private final DepartmentApplicationService departments;

  /** {@inheritDoc} */
  @Override
  public DepartmentTreeVO listTree(SessionUser actor) {
    return call(() -> departmentTree(departments.tree(operator(actor))));
  }

  /** {@inheritDoc} */
  @Override
  public DepartmentVO create(SessionUser actor, DepartmentDTO request) {
    return call(() -> department(departments.create(operator(actor), request.getName(), request.getParentId())));
  }

  /** {@inheritDoc} */
  @Override
  public DepartmentVO update(SessionUser actor, long id, DepartmentUpdateDTO request) {
    DepartmentUpdateCommand command =
        new DepartmentUpdateCommand(
            request.getName(),
            request.isParentProvided(),
            request.getParentId());
    return call(() -> department(departments.update(operator(actor), id, command)));
  }
}
