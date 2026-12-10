package com.rbac.rbac1unified.service.ddd;

import static com.rbac.rbac1unified.service.ddd.DddBoundary.call;
import static com.rbac.rbac1unified.service.ddd.DddBoundary.operator;
import static com.rbac.rbac1unified.service.ddd.DddResponses.page;
import static com.rbac.rbac1unified.service.ddd.DddResponses.user;
import static com.rbac.rbac1unified.service.ddd.DddResponses.userCreated;

import com.rbac.rbac1unified.dto.UserCreateDTO;
import com.rbac.rbac1unified.dto.UserUpdateDTO;
import com.rbac.rbac1unified.service.SessionUser;
import com.rbac.rbac1unified.service.UserService;
import com.rbac.rbac1unified.service.ddd.application.user.UserApplicationService;
import com.rbac.rbac1unified.service.ddd.application.user.UserCreateCommand;
import com.rbac.rbac1unified.service.ddd.application.user.UserUpdateCommand;
import com.rbac.rbac1unified.service.ddd.domain.user.UserStatus;
import com.rbac.rbac1unified.vo.PageVO;
import com.rbac.rbac1unified.vo.UserCreatedVO;
import com.rbac.rbac1unified.vo.UserVO;
import lombok.RequiredArgsConstructor;
import org.springframework.context.annotation.Profile;
import org.springframework.stereotype.Service;

/** 接入 DDD 业务用例，保持 UserService 的共用接口契约。 */
@Service
@Profile("ddd")
@RequiredArgsConstructor
public class DddUserService implements UserService {

  private final UserApplicationService users;

  /** {@inheritDoc} */
  @Override
  public PageVO<UserVO> list(
      SessionUser actor,
      Long departmentId,
      String keyword,
      boolean includeDepartmentName,
      int page,
      int pageSize) {
    return call(() -> page(users.list(operator(actor), departmentId, keyword, includeDepartmentName, page, pageSize), DddResponses::user));
  }

  /** {@inheritDoc} */
  @Override
  public UserVO get(SessionUser actor, long id) {
    return call(() -> user(users.get(operator(actor), id)));
  }

  /** {@inheritDoc} */
  @Override
  public UserCreatedVO create(SessionUser actor, UserCreateDTO request) {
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
  public UserVO update(SessionUser actor, long id, UserUpdateDTO request) {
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
