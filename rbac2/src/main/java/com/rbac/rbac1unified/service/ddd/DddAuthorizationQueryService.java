package com.rbac.rbac1unified.service.ddd;

import static com.rbac.rbac1unified.service.ddd.DddBoundary.call;
import static com.rbac.rbac1unified.service.ddd.DddBoundary.operator;

import com.rbac.rbac1unified.service.AuthorizationQueryService;
import com.rbac.rbac1unified.service.SessionUser;
import com.rbac.rbac1unified.service.ddd.application.auth.AuthorizationDetailsQuery;
import com.rbac.rbac1unified.vo.AuthorizationVO;
import com.rbac.rbac1unified.vo.DepartmentRefVO;
import lombok.RequiredArgsConstructor;
import org.springframework.context.annotation.Profile;
import org.springframework.stereotype.Service;

/** DDD 授权详情接口适配器。 */
@Service
@Profile("ddd")
@RequiredArgsConstructor
public class DddAuthorizationQueryService implements AuthorizationQueryService {
  private final AuthorizationDetailsQuery query;

  @Override
  public AuthorizationVO.UserDetails user(SessionUser actor, long userId) {
    return call(() -> {
      com.rbac.rbac1unified.service.ddd.application.auth.AuthorizationDetails.UserView user =
          query.user(operator(actor), userId);
      return new AuthorizationVO.UserDetails(new AuthorizationVO.User(user.id(), user.username(), user.name(),
          new DepartmentRefVO(user.departmentId(), user.departmentName()), user.status()),
          DddResponses.authorization(user.authorization()));
    });
  }
}
