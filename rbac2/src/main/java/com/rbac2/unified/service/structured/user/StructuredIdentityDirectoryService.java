package com.rbac2.unified.service.structured.user;

import static com.rbac2.unified.service.shared.ManagementFailure.Reason.NOT_FOUND;

import com.rbac2.unified.infrastructure.persistence.entity.Department;
import com.rbac2.unified.infrastructure.persistence.entity.UserAccount;
import com.rbac2.unified.infrastructure.persistence.mapper.DepartmentMapper;
import com.rbac2.unified.infrastructure.persistence.mapper.UserMapper;
import com.rbac2.unified.service.port.auth.gateway.ProfileProtection;
import com.rbac2.unified.service.port.shared.result.PageResult;
import com.rbac2.unified.service.port.user.IdentityDirectoryUseCase;
import com.rbac2.unified.service.port.user.query.ListIdentityDepartmentUsersQuery;
import com.rbac2.unified.service.port.user.query.ListIdentityDepartmentsQuery;
import com.rbac2.unified.service.port.user.result.IdentityDepartmentResult;
import com.rbac2.unified.service.port.user.result.IdentityDepartmentUserResult;
import com.rbac2.unified.service.port.user.result.IdentityUserResult;
import com.rbac2.unified.service.shared.ManagementFailure;
import com.rbac2.unified.service.structured.auth.StructuredPermissionCheckService;
import java.util.List;
import java.util.Set;
import lombok.RequiredArgsConstructor;
import org.springframework.context.annotation.Profile;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** 统一身份目录查询。按接入应用的 API 授权读取部门和启用的组织账号。 */
@Service
@Profile("structured")
@RequiredArgsConstructor
public class StructuredIdentityDirectoryService implements IdentityDirectoryUseCase {

  private final ProfileProtection<UserAccount> protection;

  private final StructuredPermissionCheckService access;
  private final DepartmentMapper departments;
  private final UserMapper users;

  /** 分页查询根部门或指定部门的直接下级。 */
  @Transactional(readOnly = true)
  @Override
  public PageResult<IdentityDepartmentResult> departments(long actorId, ListIdentityDepartmentsQuery query) {
    String application = query.application();
    Long parentId = query.parentId();
    String keyword = query.keyword();
    int page = query.page();
    int pageSize = query.pageSize();
    access.requireIdentityDirectoryApi(actorId, application, "listIdentityDepartments");
    if (parentId != null) {
      requireDepartment(parentId);
    }

    Page<Department> result =
        departments.findDirectoryLevel(parentId, keyword.strip(), PageRequest.of(page - 1, pageSize));
    List<Long> ids = result.getContent().stream().map(Department::getId).toList();
    Set<Long> parents =
        ids.isEmpty() ? Set.of() : Set.copyOf(departments.findDirectoryParentIds(ids));
    List<IdentityDepartmentResult> items =
        result.getContent().stream()
            .map(department -> new IdentityDepartmentResult(
                department.getId(), department.getId().toString(), department.getName(),
                department.getParentId(), parents.contains(department.getId())))
            .toList();
    return new PageResult<>(items, page, pageSize, result.getTotalElements());
  }

  /** 查找指定部门的启用用户，搜索范围仅限该部门。 */
  @Transactional(readOnly = true)
  @Override
  public PageResult<IdentityDepartmentUserResult> departmentUsers(long actorId, ListIdentityDepartmentUsersQuery query) {
    String application = query.application();
    long departmentId = query.departmentId();
    String keyword = query.keyword();
    int page = query.page();
    int pageSize = query.pageSize();
    access.requireIdentityDirectoryApi(actorId, application, "listIdentityDepartmentUsers");
    Department department = requireDepartment(departmentId);
    String search = keyword.strip();
    List<UserAccount> matched = users.findDirectoryUsers(
        departmentId, UserAccount.ACTIVE, "", org.springframework.data.domain.Pageable.unpaged()).stream()
        .filter(user -> search.isEmpty() || user.getUsername().contains(search)
            || protection.name(user).contains(search)).toList();
    List<IdentityDepartmentUserResult> items = matched.stream().skip((long) (page - 1) * pageSize).limit(pageSize)
        .map(user -> new IdentityDepartmentUserResult(user.getId().toString(), user.getUsername(),
            protection.name(user), departmentId, department.getName()))
        .toList();
    return new PageResult<>(items, page, pageSize, matched.size());
  }

  /** 按统一身份 ID 读取一个仍可用于选人的组织账号。 */
  @Transactional(readOnly = true)
  @Override
  public IdentityUserResult user(long actorId, String application, long userId) {
    access.requireIdentityDirectoryApi(actorId, application, "lookupIdentityUser");
    return users.findById(userId)
        .filter(user -> user.getDepartmentId() != null && UserAccount.ACTIVE.equals(user.getStatus()))
        .map(user -> new IdentityUserResult(user.getId().toString(), user.getUsername(), protection.name(user)))
        .orElseThrow(() -> new ManagementFailure(NOT_FOUND, "用户不存在。"));
  }

  /** 选中已不存在的部门时返回明确的业务错误。 */
  private Department requireDepartment(long departmentId) {
    return departments.findById(departmentId)
        .orElseThrow(() -> new ManagementFailure(NOT_FOUND, "部门不存在。"));
  }
}
