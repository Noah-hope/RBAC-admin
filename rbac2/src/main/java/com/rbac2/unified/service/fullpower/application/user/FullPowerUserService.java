package com.rbac2.unified.service.fullpower.application.user;

import com.rbac2.unified.service.fullpower.domain.user.ManagedUserRepository;
import com.rbac2.unified.service.fullpower.domain.user.UserManagement.Account;
import com.rbac2.unified.service.fullpower.domain.user.UserManagement.Listing;
import com.rbac2.unified.service.fullpower.domain.user.UserManagement.Update;
import com.rbac2.unified.service.port.department.result.DepartmentRefResult;
import com.rbac2.unified.service.port.shared.result.PageResult;
import com.rbac2.unified.service.port.shared.result.RoleRefResult;
import com.rbac2.unified.service.port.user.UserUseCase;
import com.rbac2.unified.service.port.user.command.CreateUserCommand;
import com.rbac2.unified.service.port.user.command.UpdateUserCommand;
import com.rbac2.unified.service.port.user.query.ListUsersQuery;
import com.rbac2.unified.service.port.user.result.UserCreatedResult;
import com.rbac2.unified.service.port.user.result.UserResult;
import com.rbac2.unified.service.shared.SessionUser;
import lombok.RequiredArgsConstructor;
import org.springframework.context.annotation.Primary;
import org.springframework.context.annotation.Profile;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** 用户管理入口，负责事务及共享用户结果转换。 */
@Service
@Primary
@Profile("fullpower")
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class FullPowerUserService implements UserUseCase {
  private final UserManagementCatalogService catalog;

  @Override
  public PageResult<UserResult> list(SessionUser actor, ListUsersQuery query) {
    Listing page = catalog.directory().list(actor, query.departmentId(), query.keyword(), query.includeDepartmentName(),
        query.page(), query.pageSize());
    return new PageResult<>(page.accounts().stream().map(this::view).toList(), query.page(), query.pageSize(), page.total());
  }

  @Override
  public UserResult get(SessionUser actor, long id) {
    return view(catalog.directory().get(actor, id));
  }

  @Override
  @Transactional
  public UserCreatedResult create(SessionUser actor, CreateUserCommand request) {
    ManagedUserRepository.UserProfile profile = new ManagedUserRepository.UserProfile(null, request.getUsername(), request.getName(), request.getPhone(),
        request.getDepartmentId(), request.getStatus());
    return new UserCreatedResult(view(catalog.directory().create(actor, profile, request.getInitialPassword(),
        request.getDepartmentAdministrator())));
  }

  @Override
  @Transactional
  public UserResult update(SessionUser actor, long id, UpdateUserCommand request) {
    return view(catalog.directory().update(actor, id, new Update(request.getUsername(), request.getName(), request.getPhone(),
        request.isPhoneProvided(), request.getDepartmentId(), request.getStatus(), request.getDepartmentAdministrator())));
  }

  private UserResult view(Account account) {
    ManagedUserRepository.UserProfile profile = account.profile();
    return new UserResult(profile.id(), profile.username(), profile.name(),
        new DepartmentRefResult(account.department().id(), account.department().name()), profile.status(),
        account.administrator(), account.businessRoles().stream().map(role -> new RoleRefResult(role.id(), role.name())).toList(),
        profile.phone());
  }
}
