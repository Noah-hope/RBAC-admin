package com.rbac2.unified.service.fullpower.application.permission;

import com.rbac2.unified.service.fullpower.domain.gateway.AuthorizationAccountGateway;
import com.rbac2.unified.service.fullpower.domain.gateway.PermissionCatalogReader;
import com.rbac2.unified.service.fullpower.domain.model.AccountAuthorization;
import com.rbac2.unified.service.fullpower.domain.model.AccountAuthorization.Account;
import com.rbac2.unified.service.fullpower.domain.model.AccountAuthorization.Details;
import com.rbac2.unified.service.fullpower.domain.model.DepartmentTree;
import com.rbac2.unified.service.fullpower.domain.repository.DepartmentRepository;
import com.rbac2.unified.service.fullpower.domain.repository.RoleRepository;
import com.rbac2.unified.service.port.department.result.DepartmentRefResult;
import com.rbac2.unified.service.port.permission.result.AuthorizationResult;
import com.rbac2.unified.service.port.permission.result.AuthorizationResult.User;
import com.rbac2.unified.service.port.permission.result.AuthorizationResult.UserDetails;
import com.rbac2.unified.service.port.permission.result.CatalogApplicationResult;
import com.rbac2.unified.service.port.permission.result.PermissionCatalogResult;
import com.rbac2.unified.service.port.permission.result.PermissionSummaryResult;
import lombok.RequiredArgsConstructor;
import org.springframework.context.annotation.Profile;
import org.springframework.stereotype.Service;

/** 装配账号授权详情和管理员可见的权限目录。 */
@Service
@Profile("fullpower")
@RequiredArgsConstructor
public class PermissionDirectoryCatalogService {
  private final AuthorizationAccountGateway users;
  private final RoleRepository roles;
  private final DepartmentRepository departments;
  private final PermissionCatalogReader reader;

  /** 组装用户授权详情。 */
  public AccountAuthorization accounts() {
    return new AccountAuthorization(users, roles, new DepartmentTree(departments));
  }

  /** 读取并映射按应用排列的权限目录。 */
  public PermissionCatalogResult permissions() {
    return new PermissionCatalogResult(reader.read().stream().map(app -> new CatalogApplicationResult(
        app.id(), app.name(), app.code(), app.items().stream().map(item -> new PermissionSummaryResult(
            item.id(), item.applicationId(), item.name(), item.code(), item.type(), item.parentId())).toList())).toList());
  }

  /** 映射用户及授权详情。 */
  public UserDetails toResult(Details details, AuthorizationResult authorization) {
    Account account = details.account();
    return new UserDetails(new User(account.id(), account.username(), account.name(),
        new DepartmentRefResult(account.departmentId(), account.department()), account.status()),
        authorization);
  }
}
