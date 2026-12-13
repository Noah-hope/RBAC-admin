package com.rbac2.unified.service.ddd.domain.repository;

import com.rbac2.unified.service.ddd.domain.model.Department.DirectoryEntry;
import com.rbac2.unified.service.ddd.domain.model.DomainPage;
import com.rbac2.unified.service.ddd.domain.model.User.DepartmentMember;
import com.rbac2.unified.service.ddd.domain.model.User.Identity;
import java.util.Optional;

/** 统一身份目录的只读端口，直接查询选择器所需的数据。 */
public interface IdentityDirectoryReader {

  /** 分页读取根部门或已存在部门的直接子部门。 */
  DomainPage<DirectoryEntry> departments(Long parentId, String keyword, int page, int pageSize);

  /** 在已存在部门中按账号或姓名分页查询启用用户。 */
  DomainPage<DepartmentMember> departmentUsers(
      long departmentId, String departmentName, String keyword, int page, int pageSize);

  /** 按统一身份 ID 查找组织内的启用账号。 */
  Optional<Identity> user(long userId);
}
