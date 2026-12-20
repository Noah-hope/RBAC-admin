package com.rbac2.unified.service.ddd.application.auth;

import com.rbac2.unified.service.ddd.domain.model.Department;
import com.rbac2.unified.service.ddd.domain.model.DepartmentTree;
import com.rbac2.unified.service.ddd.domain.model.User;
import com.rbac2.unified.service.ddd.domain.repository.DepartmentRepository;
import com.rbac2.unified.service.ddd.domain.repository.UserRepository;
import com.rbac2.unified.service.port.auth.IdentityDirectoryUseCase;
import com.rbac2.unified.service.port.auth.query.ListIdentityDepartmentUsersQuery;
import com.rbac2.unified.service.port.auth.query.ListIdentityDepartmentsQuery;
import com.rbac2.unified.service.port.auth.result.IdentityDepartmentResult;
import com.rbac2.unified.service.port.auth.result.IdentityDepartmentUserResult;
import com.rbac2.unified.service.port.auth.result.IdentityUserResult;
import com.rbac2.unified.service.port.common.PageResult;
import com.rbac2.unified.service.port.error.BusinessException;
import java.util.Comparator;
import java.util.List;
import lombok.RequiredArgsConstructor;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** 向接入应用提供逐级部门查询和统一身份查询。 */
@Service
@Transactional(readOnly = true)
@RequiredArgsConstructor
@ConditionalOnProperty(name = "app.backend-strategy", havingValue = "ddd")
public class DddIdentityDirectoryApplicationService implements IdentityDirectoryUseCase {

  private final DepartmentRepository departments;
  private final UserRepository users;

  /** 未指定上级时列出根部门，指定上级时只列出直属下级。 */
  @Override
  public PageResult<IdentityDepartmentResult> listIdentityDepartments(ListIdentityDepartmentsQuery query) {
    List<Department> all = departments.findAll();
    List<Department> matches = all.stream()
        .filter(d -> d.matchesQuery(query.parentId(), query.keyword()))
        .sorted(Comparator.comparing(Department::getId))
        .toList();
    if (matches.isEmpty()) {
      return new PageResult<>(query.page(), query.pageSize(), 0, List.of());
    }
    DepartmentTree tree = new DepartmentTree(all);
    long offset = Math.min(query.page() - 1, matches.size()) * query.pageSize();
    List<IdentityDepartmentResult> items = matches.stream().skip(offset).limit(query.pageSize())
        .map(d -> new IdentityDepartmentResult(d.getId(), d.getId().toString(), d.getName(),
            d.getParentId(), tree.hasChildren(d.getId()))).toList();
    return new PageResult<>(query.page(), query.pageSize(), matches.size(), items);
  }

  /** 查询部门直属用户，不展开下级。 */
  @Override
  public PageResult<IdentityDepartmentUserResult> listIdentityDepartmentUsers(
      Long departmentId, ListIdentityDepartmentUsersQuery query) {
    Department department = departments.findById(departmentId)
        .orElseThrow(() -> BusinessException.notFound("部门不存在"));
    List<User> matches = users.findByDepartmentIds(List.of(departmentId)).stream()
        .filter(user -> user.matchesQuery(null, null, query.keyword()))
        .toList();
    long offset = Math.min(query.page() - 1, matches.size()) * query.pageSize();
    List<IdentityDepartmentUserResult> items = matches.stream().skip(offset).limit(query.pageSize())
        .map(user -> new IdentityDepartmentUserResult(user.getId().toString(), user.getUsername(),
            user.getName(), departmentId, department.getName())).toList();
    return new PageResult<>(query.page(), query.pageSize(), matches.size(), items);
  }

  /** 按统一身份编号查询姓名和账号。 */
  @Override
  public IdentityUserResult lookupIdentityUser(Long userId) {
    User user = users.findById(userId).orElseThrow(() -> BusinessException.notFound("用户不存在"));
    return new IdentityUserResult(user.getId().toString(), user.getUsername(), user.getName());
  }
}
