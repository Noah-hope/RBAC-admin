package com.rbac2.unified.service.fullpower.application.user;

import com.rbac2.unified.service.fullpower.domain.model.User;
import com.rbac2.unified.service.fullpower.domain.model.User.SearchPage;
import com.rbac2.unified.service.fullpower.domain.model.UserStatus;
import com.rbac2.unified.service.port.shared.result.PageResult;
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

/** FullPower 用户管理服务，只负责事务边界与领域对象转发。 */
@Service
@Primary
@Profile("fullpower")
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class FullPowerUserService implements UserUseCase {
  private final UserCatalogService catalog;

  /** 分页查询管理范围内的用户，范围与匹配规则全部在领域对象内执行。 */
  @Override
  public PageResult<UserResult> list(SessionUser actor, ListUsersQuery query) {
    SearchPage page = User.search(
        actor,
        query.departmentId(),
        query.keyword(),
        query.includeDepartmentName(),
        query.page(),
        query.pageSize(),
        catalog.dependencies());
    return catalog.toPageResult(page, query.page(), query.pageSize());
  }

  /** 查询单个组织用户详情，管理身份与部门范围在领域对象内校验。 */
  @Override
  public UserResult get(SessionUser actor, long id) {
    return catalog.toResult(catalog.load(id).requireReadableBy(actor));
  }

  /** 在事务内新建用户并按需任命部门管理员。 */
  @Override
  @Transactional
  public UserCreatedResult create(SessionUser actor, CreateUserCommand request) {
    User created = catalog.newUser(
        request.getUsername(),
        request.getName(),
        request.getPhone(),
        request.getDepartmentId(),
        UserStatus.valueOf(request.getStatus()))
        .register(actor, request.getInitialPassword(), request.getDepartmentAdministrator());
    return catalog.toCreatedResult(created);
  }

  /** 在事务内锁定并修改用户资料、状态、部门或管理身份。 */
  @Override
  @Transactional
  public UserResult update(SessionUser actor, long id, UpdateUserCommand request) {
    User updated = catalog.loadForUpdate(id).update(
        actor,
        request.getUsername(),
        request.getName(),
        request.getPhone(),
        request.isPhoneProvided(),
        request.getDepartmentId(),
        request.getStatus() == null ? null : UserStatus.valueOf(request.getStatus()),
        request.getDepartmentAdministrator());
    return catalog.toResult(updated);
  }
}
