package com.rbac.rbac1unified.service.ddd.data;

import com.rbac.rbac1unified.config.DataProtection;
import com.rbac.rbac1unified.service.ddd.application.auth.IdentityDirectoryReader;
import org.springframework.data.domain.Pageable;
import java.util.Locale;
import com.rbac.rbac1unified.service.ddd.application.shared.PageResult;
import com.rbac.rbac1unified.service.ddd.domain.user.UserStatus;
import com.rbac.rbac1unified.mapper.DepartmentMapper;
import com.rbac.rbac1unified.mapper.UserMapper;
import com.rbac.rbac1unified.entity.Department;
import com.rbac.rbac1unified.entity.UserAccount;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.context.annotation.Profile;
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
  public PageResult<DepartmentResult> departments(
      Long parentId, String keyword, int page, int pageSize) {
    Page<Department> result =
        departments.findDirectoryLevel(parentId, keyword, PageRequest.of(page - 1, pageSize));
    List<Long> ids = result.getContent().stream().map(Department::getId).toList();
    Set<Long> parents =
        ids.isEmpty() ? Set.of() : Set.copyOf(departments.findDirectoryParentIds(ids));
    List<DepartmentResult> items = result.getContent().stream()
        .map(department -> new DepartmentResult(department.getId(), department.getName(),
            department.getParentId(), parents.contains(department.getId())))
        .toList();
    return new PageResult<>(items, page, pageSize, result.getTotalElements());
  }

  /** 按指定部门分页读取启用账号。 */
  @Override
  public PageResult<DepartmentUserResult> departmentUsers(
      long departmentId, String departmentName, String keyword, int page, int pageSize) {
    String search = keyword.toLowerCase(Locale.ROOT);
    List<DepartmentUserResult> matches = users.findDirectoryUsers(
        departmentId, UserStatus.ACTIVE.name(), "", Pageable.unpaged()).stream()
        .map(user -> new DepartmentUserResult(
            user.getId(), user.getUsername(), protection.name(user), departmentId, departmentName))
        .filter(user -> user.no().toLowerCase(Locale.ROOT).contains(search)
            || user.name().toLowerCase(Locale.ROOT).contains(search))
        .toList();
    return new PageResult<>(matches.stream().skip((long) (page - 1) * pageSize).limit(pageSize).toList(),
        page, pageSize, matches.size());
  }

  /** 只读取组织内的启用账号，对外结果仅包含选人所需字段。 */
  @Override
  public Optional<UserResult> user(long userId) {
    return users.findById(userId)
        .filter(user -> user.getDeletedAt() == null && user.getDepartmentId() != null && UserStatus.ACTIVE.name().equals(user.getStatus()))
        .map(user -> new UserResult(user.getId(), user.getUsername(), protection.name(user)));
  }
}
