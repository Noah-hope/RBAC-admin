package com.rbac2.unified.infrastructure.fullpower.user;

import com.rbac2.unified.infrastructure.persistence.entity.UserAccount;
import com.rbac2.unified.infrastructure.persistence.mapper.DepartmentMapper;
import com.rbac2.unified.infrastructure.persistence.mapper.UserMapper;
import com.rbac2.unified.infrastructure.security.DataProtection;
import com.rbac2.unified.service.fullpower.domain.gateway.IdentityDirectoryGateway;
import com.rbac2.unified.service.fullpower.domain.model.IdentityDirectory.Department;
import com.rbac2.unified.service.fullpower.domain.model.IdentityDirectory.Departments;
import com.rbac2.unified.service.fullpower.domain.model.IdentityDirectory.Person;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import lombok.RequiredArgsConstructor;
import org.springframework.context.annotation.Profile;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Repository;

/** 复用部门分页和用户资料保护。 */
@Repository
@Profile("fullpower")
@RequiredArgsConstructor
public class JpaIdentityDirectoryGateway implements IdentityDirectoryGateway {
  private final DepartmentMapper departments;
  private final UserMapper users;
  private final DataProtection protection;

  /** 按上级和关键字查询部门。 */
  @Override
  public Departments departments(Long parent, String keyword, int page, int size) {
    org.springframework.data.domain.Page<com.rbac2.unified.infrastructure.persistence.entity.Department> result =
        departments.findDirectoryLevel(parent, keyword, PageRequest.of(page - 1, size));
    List<Long> ids = result.stream().map(item -> item.getId()).toList();
    Set<Long> parents = ids.isEmpty() ? Set.of() : Set.copyOf(departments.findDirectoryParentIds(ids));
    return new Departments(result.stream().map(row -> new Department(row.getId(), row.getName(), row.getParentId(),
        parents.contains(row.getId()))).toList(), result.getTotalElements());
  }

  /** 查询部门及下级标志。 */
  @Override
  public Optional<Department> department(long id) {
    return departments.findById(id).map(row -> new Department(row.getId(), row.getName(), row.getParentId(), false));
  }

  /** 读取部门内可用的人员。 */
  @Override
  public List<Person> enabledPeople(long id) {
    return users.findDirectoryUsers(id, UserAccount.ACTIVE, "", Pageable.unpaged()).stream().map(this::person).toList();
  }

  /** 按标识读取可用人员。 */
  @Override
  public Optional<Person> enabledPerson(long id) {
    return users.findById(id).filter(user -> user.getDepartmentId() != null && user.getDeletedAt() == null
        && UserAccount.ACTIVE.equals(user.getStatus())).map(this::person);
  }

  private Person person(UserAccount user) {
    return new Person(user.getId(), user.getUsername(), protection.name(user));
  }
}
