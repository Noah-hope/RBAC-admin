package com.rbac2.unified.service.ddd.user;

import com.rbac2.unified.service.ddd.application.user.UserApplicationService;
import com.rbac2.unified.service.ddd.application.user.UserCreateCommand;
import com.rbac2.unified.service.ddd.application.user.UserUpdateCommand;
import com.rbac2.unified.service.ddd.domain.user.UserStatus;
import com.rbac2.unified.service.ddd.shared.DddResponses;
import com.rbac2.unified.service.port.shared.result.PageResult;
import com.rbac2.unified.service.port.user.UserUseCase;
import com.rbac2.unified.service.port.user.command.CreateUserCommand;
import com.rbac2.unified.service.port.user.command.UpdateUserCommand;
import com.rbac2.unified.service.port.user.query.ListUsersQuery;
import com.rbac2.unified.service.port.user.result.UserCreatedResult;
import com.rbac2.unified.service.port.user.result.UserResult;
import com.rbac2.unified.service.shared.SessionUser;
import lombok.RequiredArgsConstructor;
import org.springframework.context.annotation.Profile;
import org.springframework.stereotype.Service;
import static com.rbac2.unified.service.ddd.shared.DddBoundary.call;
import static com.rbac2.unified.service.ddd.shared.DddBoundary.operator;
import static com.rbac2.unified.service.ddd.shared.DddResponses.page;
import static com.rbac2.unified.service.ddd.shared.DddResponses.user;
import static com.rbac2.unified.service.ddd.shared.DddResponses.userCreated;

/** 接入 DDD 业务用例，保持 UserUseCase 的共用接口契约。 */
@Service
@Profile("ddd")
@RequiredArgsConstructor
public class DddUserService implements com.rbac2.unified.service.port.user.UserUseCase {

  private final UserApplicationService users;

  /** {@inheritDoc} */
  @Override
  public PageResult<UserResult> list(SessionUser actor, ListUsersQuery query) {
    Long departmentId = query.departmentId();
    String keyword = query.keyword();
    boolean includeDepartmentName = query.includeDepartmentName();
    int page = query.page();
    int pageSize = query.pageSize();
    return call(() -> page(users.list(operator(actor), departmentId, keyword, includeDepartmentName, page, pageSize), DddResponses::user));
  }

  /** {@inheritDoc} */
  @Override
  public UserResult get(SessionUser actor, long id) {
    return call(() -> user(users.get(operator(actor), id)));
  }

  /** {@inheritDoc} */
  @Override
  public UserCreatedResult create(SessionUser actor, CreateUserCommand request) {
    UserCreateCommand command =
        new UserCreateCommand(
            request.getUsername(),
            request.getInitialPassword(),
            request.getName(),
            request.getDepartmentId(),
            UserStatus.valueOf(request.getStatus()),
            request.getDepartmentAdministrator(), request.getPhone());
    return call(() -> userCreated(users.create(operator(actor), command)));
  }

  /** {@inheritDoc} */
  @Override
  public UserResult update(SessionUser actor, long id, UpdateUserCommand request) {
    UserUpdateCommand command =
        new UserUpdateCommand(
            request.getUsername(),
            request.getName(),
            request.getDepartmentId(),
            request.getStatus() == null ? null : UserStatus.valueOf(request.getStatus()),
            request.getDepartmentAdministrator(), request.getPhone(), request.isPhoneProvided());
    return call(() -> user(users.update(operator(actor), id, command)));
  }
}
