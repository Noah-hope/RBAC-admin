package com.rbac2.unified.service.fullpower.application.auth;

import com.rbac2.unified.service.port.auth.IdentityDirectoryUseCase;
import com.rbac2.unified.service.port.auth.query.ListIdentityDepartmentUsersQuery;
import com.rbac2.unified.service.port.auth.query.ListIdentityDepartmentsQuery;
import com.rbac2.unified.service.port.auth.result.IdentityDepartmentResult;
import com.rbac2.unified.service.port.auth.result.IdentityDepartmentUserResult;
import com.rbac2.unified.service.port.auth.result.IdentityUserResult;
import com.rbac2.unified.service.port.common.PageResult;
import lombok.RequiredArgsConstructor;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** 统一身份目录的只读事务入口。 */
@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
@ConditionalOnProperty(name = "app.backend-strategy", havingValue = "fullpower")
public class FullPowerIdentityDirectoryApplicationService implements IdentityDirectoryUseCase {

  private final IdentityDirectoryCatalogService catalog;

  /** 未指定上级时列出根部门，指定上级时只列出直属下级。 */
  @Override
  public PageResult<IdentityDepartmentResult> listIdentityDepartments(ListIdentityDepartmentsQuery query) {
    return catalog.listIdentityDepartments(query);
  }

  /** 查询部门直属用户，不展开下级。 */
  @Override
  public PageResult<IdentityDepartmentUserResult> listIdentityDepartmentUsers(
      Long departmentId, ListIdentityDepartmentUsersQuery query) {
    return catalog.listIdentityDepartmentUsers(departmentId, query);
  }

  /** 按统一身份编号查询姓名和账号。 */
  @Override
  public IdentityUserResult lookupIdentityUser(Long userId) {
    return catalog.lookupIdentityUser(userId);
  }
}
