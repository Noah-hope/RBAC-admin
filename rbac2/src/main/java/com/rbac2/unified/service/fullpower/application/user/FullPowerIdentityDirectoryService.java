package com.rbac2.unified.service.fullpower.application.user;

import com.rbac2.unified.service.fullpower.application.auth.AccessCatalogService;
import com.rbac2.unified.service.fullpower.domain.user.IdentityDirectory;
import com.rbac2.unified.service.fullpower.domain.user.IdentityDirectory.DepartmentPeople;
import com.rbac2.unified.service.fullpower.domain.user.IdentityDirectoryRepository;
import com.rbac2.unified.service.fullpower.domain.user.IdentityDirectoryRepository.Departments;
import com.rbac2.unified.service.fullpower.domain.user.IdentityDirectoryRepository.Person;
import com.rbac2.unified.service.port.shared.result.PageResult;
import com.rbac2.unified.service.port.user.IdentityDirectoryUseCase;
import com.rbac2.unified.service.port.user.query.ListIdentityDepartmentUsersQuery;
import com.rbac2.unified.service.port.user.query.ListIdentityDepartmentsQuery;
import com.rbac2.unified.service.port.user.result.IdentityDepartmentResult;
import com.rbac2.unified.service.port.user.result.IdentityDepartmentUserResult;
import com.rbac2.unified.service.port.user.result.IdentityUserResult;
import lombok.RequiredArgsConstructor;
import org.springframework.context.annotation.Primary;
import org.springframework.context.annotation.Profile;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** 对外统一身份目录的查询和结果映射。 */
@Service
@Primary
@Profile("fullpower")
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class FullPowerIdentityDirectoryService implements IdentityDirectoryUseCase {
  private final IdentityDirectoryRepository directory;
  private final AccessCatalogService access;

  @Override
  public PageResult<IdentityDepartmentResult> departments(long actor, ListIdentityDepartmentsQuery query) {
    Departments result = directory(actor).departments(query.application(), query.parentId(),
        query.keyword(), query.page(), query.pageSize());
    return new PageResult<>(result.items().stream().map(row -> new IdentityDepartmentResult(row.id(),
        Long.toString(row.id()), row.name(), row.parentId(), row.hasChildren())).toList(),
        query.page(), query.pageSize(), result.total());
  }

  @Override
  public PageResult<IdentityDepartmentUserResult> departmentUsers(long actor, ListIdentityDepartmentUsersQuery query) {
    DepartmentPeople result = directory(actor).people(query.application(), query.departmentId(),
        query.keyword(), query.page(), query.pageSize());
    return new PageResult<>(result.items().stream().map(row -> new IdentityDepartmentUserResult(
        Long.toString(row.id()), row.username(), row.name(), result.department().id(), result.department().name()))
        .toList(), query.page(), query.pageSize(), result.total());
  }

  @Override
  public IdentityUserResult user(long actor, String application, long id) {
    Person person = directory(actor).person(application, id);
    return new IdentityUserResult(Long.toString(person.id()), person.username(), person.name());
  }

  private IdentityDirectory directory(long actor) {
    return new IdentityDirectory(directory, access.access(actor));
  }
}
