package com.rbac2.unified.service.fullpower.domain.model;

import static com.rbac2.unified.service.shared.ManagementFailure.Reason.NOT_FOUND;

import com.rbac2.unified.service.fullpower.domain.gateway.IdentityDirectoryGateway;
import com.rbac2.unified.service.shared.ManagementFailure;
import java.util.List;
import lombok.RequiredArgsConstructor;

/** 只在调用者持有目标应用的目录接口权限时返回选人信息。 */
@RequiredArgsConstructor
public final class IdentityDirectory {
  private final IdentityDirectoryGateway repository;
  private final AccountAccess access;

  /** 校验目录访问权并按上级列出部门。 */
  public Departments departments(String code, Long parent, String keyword, int page, int size) {
    access.requireDirectoryApi(code, "listIdentityDepartments");
    if (parent != null) {
      requireDepartment(parent);
    }
    return repository.departments(parent, keyword.strip(), page, size);
  }

  /** 筛选可见部门的在职人员。 */
  public DepartmentPeople people(String code, long id, String keyword, int page, int size) {
    access.requireDirectoryApi(code, "listIdentityDepartmentUsers");
    Department department = requireDepartment(id);
    String text = keyword.strip();
    List<Person> found = repository.enabledPeople(id).stream()
        .filter(person -> person.username().contains(text) || person.name().contains(text)).toList();
    return new DepartmentPeople(department, found.stream().skip((long) (page - 1) * size).limit(size).toList(),
        found.size());
  }

  /** 部门内启用用户的一页。 */
  public record DepartmentPeople(Department department, List<Person> items, long total) {}

  /** 查找目录中可用的账号。 */
  public Person person(String code, long id) {
    access.requireDirectoryApi(code, "lookupIdentityUser");
    return repository.enabledPerson(id).orElseThrow(() -> new ManagementFailure(NOT_FOUND, "用户不存在。"));
  }

  private Department requireDepartment(long id) {
    return repository.department(id).orElseThrow(() -> new ManagementFailure(NOT_FOUND, "部门不存在。"));
  }

  /** 目录部门及其下级标志。 */
  public record Department(long id, String name, Long parentId, boolean hasChildren) {}

  /** 部门目录查询页。 */
  public record Departments(List<Department> items, long total) {}

  /** 对外可见的账号资料。 */
  public record Person(long id, String username, String name) {}
}
