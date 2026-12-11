package com.rbac2.unified.service.ddd.user;

import com.rbac2.unified.service.ddd.application.auth.IdentityDirectoryApplicationService;
import com.rbac2.unified.service.ddd.shared.DddResponses;
import com.rbac2.unified.service.port.shared.result.PageResult;
import com.rbac2.unified.service.port.user.IdentityDirectoryUseCase;
import com.rbac2.unified.service.port.user.query.ListIdentityDepartmentUsersQuery;
import com.rbac2.unified.service.port.user.query.ListIdentityDepartmentsQuery;
import com.rbac2.unified.service.port.user.result.IdentityDepartmentResult;
import com.rbac2.unified.service.port.user.result.IdentityDepartmentUserResult;
import com.rbac2.unified.service.port.user.result.IdentityUserResult;
import lombok.RequiredArgsConstructor;
import org.springframework.context.annotation.Profile;
import org.springframework.stereotype.Service;
import static com.rbac2.unified.service.ddd.shared.DddBoundary.call;
import static com.rbac2.unified.service.ddd.shared.DddResponses.identityUser;
import static com.rbac2.unified.service.ddd.shared.DddResponses.page;

/** 接入 DDD 业务用例，保持 IdentityDirectoryUseCase 的共用接口契约。 */
@Service
@Profile("ddd")
@RequiredArgsConstructor
public class DddIdentityDirectoryService implements IdentityDirectoryUseCase {

  private final IdentityDirectoryApplicationService directory;

  /** {@inheritDoc} */
  @Override
  public PageResult<IdentityDepartmentResult> departments(long actorId, ListIdentityDepartmentsQuery query) {
    String application = query.application();
    Long parentId = query.parentId();
    String keyword = query.keyword();
    int page = query.page();
    int pageSize = query.pageSize();
    return call(() -> page(directory.departments(actorId, application, parentId, keyword, page, pageSize), DddResponses::identityDepartment));
  }

  /** {@inheritDoc} */
  @Override
  public PageResult<IdentityDepartmentUserResult> departmentUsers(long actorId, ListIdentityDepartmentUsersQuery query) {
    String application = query.application();
    long departmentId = query.departmentId();
    String keyword = query.keyword();
    int page = query.page();
    int pageSize = query.pageSize();
    return call(() -> page(directory.departmentUsers(actorId, application, departmentId, keyword, page, pageSize), DddResponses::identityDepartmentUser));
  }

  /** {@inheritDoc} */
  @Override
  public IdentityUserResult user(long actorId, String application, long userId) {
    return call(() -> identityUser(directory.user(actorId, application, userId)));
  }
}
