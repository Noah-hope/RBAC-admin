package com.rbac2.unified.service.ddd.application.user;

import static com.rbac2.unified.service.shared.ManagementFailure.Reason.NOT_FOUND;

import com.rbac2.unified.service.ddd.application.auth.DddPermissionCheckService;
import com.rbac2.unified.service.ddd.domain.model.Department.DirectoryEntry;
import com.rbac2.unified.service.ddd.domain.model.Department;
import com.rbac2.unified.service.ddd.domain.model.DomainPage;
import com.rbac2.unified.service.ddd.domain.model.User.DepartmentMember;
import com.rbac2.unified.service.ddd.domain.model.User.Identity;
import com.rbac2.unified.service.ddd.domain.repository.DepartmentRepository;
import com.rbac2.unified.service.ddd.domain.repository.IdentityDirectoryReader;
import com.rbac2.unified.service.port.shared.result.PageResult;
import com.rbac2.unified.service.port.user.IdentityDirectoryUseCase;
import com.rbac2.unified.service.port.user.query.ListIdentityDepartmentUsersQuery;
import com.rbac2.unified.service.port.user.query.ListIdentityDepartmentsQuery;
import com.rbac2.unified.service.port.user.result.IdentityDepartmentResult;
import com.rbac2.unified.service.port.user.result.IdentityDepartmentUserResult;
import com.rbac2.unified.service.port.user.result.IdentityUserResult;
import com.rbac2.unified.service.shared.ManagementFailure;
import java.util.function.Function;
import lombok.RequiredArgsConstructor;
import org.springframework.context.annotation.Profile;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** 组织统一身份目录查询，先检查目标应用授权，再读取目录。 */
@Service
@Profile("ddd")
@RequiredArgsConstructor
public class DddIdentityDirectoryService implements IdentityDirectoryUseCase {

  private final DddPermissionCheckService access;
  private final DepartmentRepository departments;
  private final IdentityDirectoryReader directory;

  /** 分页查询根部门或指定部门的直接下级。 */
  @Override
  @Transactional(readOnly = true)
  public PageResult<IdentityDepartmentResult> departments(long userId, ListIdentityDepartmentsQuery query) {
    String application = query.application();
    Long parentId = query.parentId();
    String keyword = query.keyword();
    int page = query.page();
    int pageSize = query.pageSize();
    access.requireIdentityDirectoryApi(userId, application, "listIdentityDepartments");
    if (parentId != null) {
      requireDepartment(parentId);
    }
    return page(directory.departments(parentId, keyword.strip(), page, pageSize),
        page, pageSize, DddIdentityDirectoryService::identityDepartment);
  }

  /** 查找指定部门的启用用户，搜索范围仅限该部门。 */
  @Override
  @Transactional(readOnly = true)
  public PageResult<IdentityDepartmentUserResult> departmentUsers(long userId, ListIdentityDepartmentUsersQuery query) {
    String application = query.application();
    long departmentId = query.departmentId();
    String keyword = query.keyword();
    int page = query.page();
    int pageSize = query.pageSize();
    access.requireIdentityDirectoryApi(userId, application, "listIdentityDepartmentUsers");
    Department department = requireDepartment(departmentId);
    return page(directory.departmentUsers(departmentId, department.getName(), keyword.strip(), page, pageSize),
        page, pageSize, DddIdentityDirectoryService::identityDepartmentUser);
  }

  /** 按统一身份 ID 读取一个仍可用于选人的组织账号。 */
  @Override
  @Transactional(readOnly = true)
  public IdentityUserResult user(long actorId, String application, long userId) {
    access.requireIdentityDirectoryApi(actorId, application, "lookupIdentityUser");
    return identityUser(directory.user(userId).orElseThrow(() -> new ManagementFailure(NOT_FOUND, "用户不存在。")));
  }

  /** 选中已不存在的部门时返回明确的业务错误。 */
  private Department requireDepartment(long departmentId) {
    return departments.findById(departmentId)
        .orElseThrow(() -> new ManagementFailure(NOT_FOUND, "部门不存在。"));
  }

  private static IdentityDepartmentUserResult identityDepartmentUser(DepartmentMember row) {
    return new IdentityDepartmentUserResult(
        Long.toString(row.userId()), row.no(), row.name(), row.departmentId(), row.departmentName());
  }

  private static IdentityDepartmentResult identityDepartment(DirectoryEntry row) {
    return new IdentityDepartmentResult(row.id(), Long.toString(row.id()), row.name(), row.parentId(), row.hasChildren());
  }

  private static IdentityUserResult identityUser(Identity row) {
    return new IdentityUserResult(Long.toString(row.userId()), row.no(), row.name());
  }

  private static <R, T> PageResult<T> page(
      DomainPage<R> result, int page, int pageSize, Function<R, T> mapper) {
    return new PageResult<>(
        result.items().stream().map(mapper).toList(),
        page,
        pageSize,
        result.total());
  }
}
