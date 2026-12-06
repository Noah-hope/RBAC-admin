package com.rbac.rbac1unified.service.ddd;

import static com.rbac.rbac1unified.service.ddd.DddBoundary.call;
import static com.rbac.rbac1unified.service.ddd.DddResponses.identityUser;
import static com.rbac.rbac1unified.service.ddd.DddResponses.page;

import com.rbac.rbac1unified.service.IdentityDirectoryService;
import com.rbac.rbac1unified.service.ddd.application.auth.IdentityDirectoryApplicationService;
import com.rbac.rbac1unified.vo.IdentityDepartmentUserVO;
import com.rbac.rbac1unified.vo.IdentityDepartmentVO;
import com.rbac.rbac1unified.vo.IdentityUserVO;
import com.rbac.rbac1unified.vo.PageVO;
import lombok.RequiredArgsConstructor;
import org.springframework.context.annotation.Profile;
import org.springframework.stereotype.Service;

/** 接入 DDD 业务用例，保持 IdentityDirectoryService 的共用接口契约。 */
@Service
@Profile("ddd")
@RequiredArgsConstructor
public class DddIdentityDirectoryService implements IdentityDirectoryService {

  private final IdentityDirectoryApplicationService directory;

  /** {@inheritDoc} */
  @Override
  public PageVO<IdentityDepartmentVO> departments(
      long actorId, String application, Long parentId, String keyword, int page, int pageSize) {
    return call(() -> page(directory.departments(actorId, application, parentId, keyword, page, pageSize), DddResponses::identityDepartment));
  }

  /** {@inheritDoc} */
  @Override
  public PageVO<IdentityDepartmentUserVO> departmentUsers(
      long actorId, String application, long departmentId, String keyword, int page, int pageSize) {
    return call(() -> page(directory.departmentUsers(actorId, application, departmentId, keyword, page, pageSize), DddResponses::identityDepartmentUser));
  }

  /** {@inheritDoc} */
  @Override
  public IdentityUserVO user(long actorId, String application, long userId) {
    return call(() -> identityUser(directory.user(actorId, application, userId)));
  }
}
