package com.rbac2.unified.service.fullpower.domain.user;

import java.util.List;
import java.util.Optional;

/** 对外身份目录的只读端口。 */
public interface IdentityDirectoryRepository {
  record Department(long id, String name, Long parentId, boolean hasChildren) {}
  record Departments(List<Department> items, long total) {}
  record Person(long id, String username, String name) {}

  Departments departments(Long parent, String keyword, int page, int size);
  Optional<Department> department(long id);
  List<Person> enabledPeople(long department);
  Optional<Person> enabledPerson(long id);
}
