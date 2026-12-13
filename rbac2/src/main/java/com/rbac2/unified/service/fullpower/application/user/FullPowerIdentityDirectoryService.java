package com.rbac2.unified.service.fullpower.application.user;

import com.rbac2.unified.service.fullpower.domain.model.IdentityDirectory.DepartmentPeople;
import com.rbac2.unified.service.fullpower.domain.model.IdentityDirectory.Departments;
import com.rbac2.unified.service.fullpower.domain.model.IdentityDirectory.Person;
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
  private final UserCatalogService catalog;

  /** 按上级查询部门目录。 */
  @Override
  public PageResult<IdentityDepartmentResult> departments(long actor, ListIdentityDepartmentsQuery query) {
    Departments result = catalog.identity(actor).departments(
        query.application(), query.parentId(), query.keyword(), query.page(), query.pageSize());
    return catalog.toResult(result, query);
  }

  /** 列出部门内可用的账号。 */
  @Override
  public PageResult<IdentityDepartmentUserResult> departmentUsers(long actor, ListIdentityDepartmentUsersQuery query) {
    DepartmentPeople result = catalog.identity(actor).people(
        query.application(), query.departmentId(), query.keyword(), query.page(), query.pageSize());
    return catalog.toResult(result, query);
  }

  /** 按标识查询目录中的用户。 */
  @Override
  public IdentityUserResult user(long actor, String application, long id) {
    Person person = catalog.identity(actor).person(application, id);
    return catalog.toResult(person);
  }
}
