package com.rbac2.unified.service.fullpower.domain.gateway;

import com.rbac2.unified.service.fullpower.domain.model.IdentityDirectory.Department;
import com.rbac2.unified.service.fullpower.domain.model.IdentityDirectory.Departments;
import com.rbac2.unified.service.fullpower.domain.model.IdentityDirectory.Person;
import java.util.List;
import java.util.Optional;

/** 对外身份目录的只读端口。 */
public interface IdentityDirectoryGateway {

  /** 按上级和关键字查询部门。 */
  Departments departments(Long parent, String keyword, int page, int size);

  /** 查询部门及下级标志。 */
  Optional<Department> department(long id);

  /** 读取部门内可用的人员。 */
  List<Person> enabledPeople(long department);

  /** 按标识读取可用人员。 */
  Optional<Person> enabledPerson(long id);
}
