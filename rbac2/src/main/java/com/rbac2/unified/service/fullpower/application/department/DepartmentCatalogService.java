package com.rbac2.unified.service.fullpower.application.department;

import static com.rbac2.unified.service.shared.ManagementFailure.Reason.NOT_FOUND;

import com.rbac2.unified.service.fullpower.domain.collaboration.DepartmentDependencies;
import com.rbac2.unified.service.fullpower.domain.model.Department;
import com.rbac2.unified.service.fullpower.domain.model.DepartmentTree;
import com.rbac2.unified.service.fullpower.domain.model.DepartmentTree.Node;
import com.rbac2.unified.service.fullpower.domain.repository.DepartmentRepository;
import com.rbac2.unified.service.port.audit.gateway.OperationLogWriter;
import com.rbac2.unified.service.port.department.result.DepartmentNodeResult;
import com.rbac2.unified.service.port.department.result.DepartmentResult;
import com.rbac2.unified.service.port.department.result.DepartmentTreeResult;
import com.rbac2.unified.service.shared.ManagementFailure;
import java.util.List;
import lombok.RequiredArgsConstructor;
import org.springframework.context.annotation.Profile;
import org.springframework.stereotype.Service;

/** 为组织用例和审计查询装配同一个部门目录模型。 */
@Service
@Profile("fullpower")
@RequiredArgsConstructor
public class DepartmentCatalogService {
  private final DepartmentRepository departments;
  private final OperationLogWriter audit;

  /** 加载组织树所需的部门端口。 */
  public DepartmentTree directory() {
    return new DepartmentTree(departments);
  }

  private DepartmentDependencies dependencies() {
    return new DepartmentDependencies(departments, directory(), audit);
  }

  /** 绑定新部门的协作者。 */
  public Department draft(String name, Long parentId) {
    return Department.create(name, parentId, dependencies());
  }

  /** 恢复要修改的部门。 */
  public Department load(long id) {
    return departments.find(id).orElseThrow(() -> new ManagementFailure(NOT_FOUND, "部门不存在。"))
        .attach(dependencies());
  }

  /** 递归映射可见的部门树。 */
  public DepartmentTreeResult toResult(List<Node> nodes) {
    return new DepartmentTreeResult(nodes.stream().map(this::node).toList());
  }

  private DepartmentNodeResult node(Node node) {
    Department department = node.department();
    return new DepartmentNodeResult(department.id(), department.name(), department.parentId(),
        node.children().stream().map(this::node).toList());
  }

  /** 映射部门及其上级标识。 */
  public DepartmentResult toResult(Department department) {
    return new DepartmentResult(department.id(), department.name(), department.parentId());
  }
}
