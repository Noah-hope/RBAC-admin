package com.rbac2.unified.service.fullpower.domain.user;

import com.rbac2.unified.service.fullpower.domain.auth.AccountAccess;
import com.rbac2.unified.service.fullpower.domain.user.IdentityDirectoryRepository.Department;
import com.rbac2.unified.service.fullpower.domain.user.IdentityDirectoryRepository.Departments;
import com.rbac2.unified.service.fullpower.domain.user.IdentityDirectoryRepository.Person;
import com.rbac2.unified.service.shared.ManagementFailure;
import java.util.List;
import lombok.RequiredArgsConstructor;
import static com.rbac2.unified.service.shared.ManagementFailure.Reason.NOT_FOUND;

/** 只在调用者持有目标应用的目录接口权限时返回选人信息。 */
@RequiredArgsConstructor
public final class IdentityDirectory {
  private final IdentityDirectoryRepository repository;
  private final AccountAccess access;

  public Departments departments(String code, Long parent, String keyword, int page, int size) {
    access.requireDirectoryApi(code, "listIdentityDepartments");
    if (parent != null) {
      requireDepartment(parent);
    }
    return repository.departments(parent, keyword.strip(), page, size);
  }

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

  public Person person(String code, long id) {
    access.requireDirectoryApi(code, "lookupIdentityUser");
    return repository.enabledPerson(id).orElseThrow(() -> new ManagementFailure(NOT_FOUND, "用户不存在。"));
  }

  private Department requireDepartment(long id) {
    return repository.department(id).orElseThrow(() -> new ManagementFailure(NOT_FOUND, "部门不存在。"));
  }
}
