package com.rbac2.unified.infrastructure.ddd;

import com.rbac2.unified.infrastructure.persistence.entity.Department;
import com.rbac2.unified.infrastructure.persistence.mapper.DepartmentMapper;
import com.rbac2.unified.infrastructure.persistence.mapper.UserMapper;
import com.rbac2.unified.infrastructure.security.DataProtection;
import com.rbac2.unified.service.ddd.domain.model.Department.DirectoryEntry;
import com.rbac2.unified.service.ddd.domain.model.DomainPage;
import com.rbac2.unified.service.ddd.domain.model.User.DepartmentMember;
import com.rbac2.unified.service.ddd.domain.model.User.Identity;
import com.rbac2.unified.service.ddd.domain.model.UserStatus;
import com.rbac2.unified.service.ddd.domain.repository.IdentityDirectoryReader;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import java.util.Set;
import lombok.RequiredArgsConstructor;
import org.springframework.context.annotation.Profile;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Component;

/** 统一身份目录的 JPA 查询适配器。目录读取不需要装载用户的角色集合。 */
@Component
@Profile("ddd")
@RequiredArgsConstructor
public class IdentityDirectoryReaderAdapter implements IdentityDirectoryReader {

  private final DepartmentMapper departments;
  private final UserMapper users;
  private final DataProtection protection;

  /** 在数据库中分页读取本层部门，再批量解析当前页能展开的节点。 */
  @Override
  public DomainPage<DirectoryEntry> departments(
      Long parentId, String keyword, int page, int pageSize) {
    Page<Department> result =
        departments.findDirectoryLevel(parentId, keyword, PageRequest.of(page - 1, pageSize));
    List<Long> ids = result.getContent().stream().map(Department::getId).toList();
    Set<Long> parents =
        ids.isEmpty() ? Set.of() : Set.copyOf(departments.findDirectoryParentIds(ids));
    List<DirectoryEntry> items = result.getContent().stream()
        .map(department -> new DirectoryEntry(department.getId(), department.getName(),
            department.getParentId(), parents.contains(department.getId())))
        .toList();
    return new DomainPage<>(items, result.getTotalElements());
  }

  /** 按指定部门分页读取启用账号。 */
  @Override
  public DomainPage<DepartmentMember> departmentUsers(
      long departmentId, String departmentName, String keyword, int page, int pageSize) {
    String search = keyword.toLowerCase(Locale.ROOT);
    List<DepartmentMember> matches = users.findDirectoryUsers(
        departmentId, UserStatus.ACTIVE.name(), "", Pageable.unpaged()).stream()
        .map(user -> new DepartmentMember(
            user.getId(), user.getUsername(), protection.name(user), departmentId, departmentName))
        .filter(user -> user.no().toLowerCase(Locale.ROOT).contains(search)
            || user.name().toLowerCase(Locale.ROOT).contains(search))
        .toList();
    return new DomainPage<>(matches.stream().skip((long) (page - 1) * pageSize).limit(pageSize).toList(),
        matches.size());
  }

  /** 只读取组织内的启用账号，对外结果仅包含选人所需字段。 */
  @Override
  public Optional<Identity> user(long userId) {
    return users.findById(userId)
        .filter(user -> user.getDeletedAt() == null && user.getDepartmentId() != null && UserStatus.ACTIVE.name().equals(user.getStatus()))
        .map(user -> new Identity(user.getId(), user.getUsername(), protection.name(user)));
  }
}
