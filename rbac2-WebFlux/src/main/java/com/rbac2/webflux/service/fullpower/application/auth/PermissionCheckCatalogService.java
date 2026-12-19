package com.rbac2.webflux.service.fullpower.application.auth;

import com.rbac2.webflux.service.fullpower.domain.collaboration.UserDependencies;
import com.rbac2.webflux.service.fullpower.domain.model.User;
import com.rbac2.webflux.service.fullpower.domain.repository.UserRepository;
import com.rbac2.webflux.service.port.auth.result.IdentityCurrentUserResult;
import com.rbac2.webflux.service.port.common.CurrentIdentity;
import com.rbac2.webflux.service.port.common.CurrentIdentityGateway;
import com.rbac2.webflux.service.port.error.BusinessException;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import reactor.core.publisher.Flux;
import reactor.core.publisher.Mono;

/** 按可信身份加载用户，为四条查询装配同一套领域协作者。 */
@Service
@RequiredArgsConstructor
public class PermissionCheckCatalogService {
  private final CurrentIdentityGateway identities;
  private final UserRepository users;
  private final UserDependencies dependencies;

  /** 仅在本次订阅内组合用户及其授权结果。 */
  public Mono<CurrentAuthorization> currentAuthorization() {
    return identities.currentIdentity()
        .flatMap(this::loadAuthorization);
  }

  /** 先装配用户，再由用户读取当前应用的有效授权。 */
  private Mono<CurrentAuthorization> loadAuthorization(CurrentIdentity identity) {
    return loadUser(identity.userId())
        .flatMap(user -> user.grants(identity.applicationCode())
            .switchIfEmpty(Mono.error(BusinessException.unauthenticated("应用不存在")))
            .map(grants -> new CurrentAuthorization(user, grants)));
  }

  private Mono<User> loadUser(Long userId) {
    return users.findById(userId)
        .switchIfEmpty(Mono.error(BusinessException.unauthenticated("用户不存在")))
        .map(user -> user.attach(dependencies));
  }

  /** 由用户使用本次授权结果筛选接口。 */
  public Flux<String> allowedOperations() {
    return currentAuthorization()
        .flatMapMany(auth -> auth.user().allowedOperations(auth.grants()));
  }

  /** 只投影接入方需要的身份字段。 */
  public IdentityCurrentUserResult toResult(CurrentAuthorization auth) {
    User user = auth.user();
    return new IdentityCurrentUserResult(user.getId().toString(), auth.grants().roles(),
        auth.grants().permissions(), user.getUsername(), user.getName());
  }

  /** 同一次查询的用户和授权快照，不在请求之间复用。 */
  public record CurrentAuthorization(User user, User.Grants grants) {
  }
}
