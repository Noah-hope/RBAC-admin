package com.rbac2.webflux.service.fullpower.application.auth;

import static com.rbac2.webflux.service.port.common.ResourceStatus.ACTIVE;
import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import com.rbac2.webflux.infrastructure.security.ReactiveIdentityGateway;
import com.rbac2.webflux.service.fullpower.domain.collaboration.UserDependencies;
import com.rbac2.webflux.service.fullpower.domain.model.Api;
import com.rbac2.webflux.service.fullpower.domain.model.BusinessApplication;
import com.rbac2.webflux.service.fullpower.domain.model.Permission;
import com.rbac2.webflux.service.fullpower.domain.model.PermissionCatalog;
import com.rbac2.webflux.service.fullpower.domain.model.Role;
import com.rbac2.webflux.service.fullpower.domain.model.User;
import com.rbac2.webflux.service.fullpower.domain.repository.UserRepository;
import com.rbac2.webflux.service.port.common.CurrentIdentity;
import com.rbac2.webflux.service.port.error.BusinessException;
import java.util.List;
import java.util.Set;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import reactor.core.publisher.Flux;
import reactor.core.publisher.Mono;
import reactor.core.scheduler.Schedulers;
import reactor.test.StepVerifier;
import reactor.util.context.Context;

/** 验证应用服务、目录装配和订阅身份传递。 */
class PermissionCheckServiceTest {
  private final UserRepository users = mock(UserRepository.class);
  private final UserDependencies dependencies = new UserDependencies(
      () -> Flux.just(new Role(1L, "教师", ACTIVE, Set.of(), Set.of(1L))),
      id -> Flux.just(new Api(id, "Z", Set.of(1L)), new Api(id, "A", Set.of(1L)),
          new Api(id, "Z", Set.of(1L))),
      code -> Mono.just(new PermissionCatalog(new BusinessApplication(1L, code, ACTIVE),
          List.of(new Permission(1L, 1L, null, "view", ACTIVE)))));
  private final PermissionCheckCatalogService catalog =
      new PermissionCheckCatalogService(new ReactiveIdentityGateway(), users, dependencies);
  private final FullPowerPermissionCheckApplicationService service =
      new FullPowerPermissionCheckApplicationService(catalog);

  @Test
  @DisplayName("同一查询跨线程重复订阅时各自装配当前身份，未绑定身份不能调用")
  void contextPerSubscriber() {
    when(users.findById(1L)).thenReturn(Mono.just(user(1L, Set.of(1L))));
    when(users.findById(2L)).thenReturn(Mono.just(user(2L, Set.of())));
    Mono<List<String>> operations = service.listApiAuthorities().subscribeOn(Schedulers.parallel());
    StepVerifier.create(operations.contextWrite(identity(1L)))
        .expectNext(List.of("A", "Z"))
        .verifyComplete();
    StepVerifier.create(operations.contextWrite(identity(2L)))
        .expectNext(List.of())
        .verifyComplete();
    StepVerifier.create(operations)
        .expectError(BusinessException.class)
        .verify();
    StepVerifier.create(service.getApiAuthority("A").contextWrite(identity(1L)))
        .expectNext(true)
        .verifyComplete();
    StepVerifier.create(service.checkIdentityPermission("unknown").contextWrite(identity(1L)))
        .expectNext(false)
        .verifyComplete();
  }

  @Test
  @DisplayName("目录将用户和有效授权映射成身份结果，用户缺失不能作为空权限返回")
  void currentAuthorization() {
    when(users.findById(1L)).thenReturn(Mono.just(user(1L, Set.of(1L))));
    when(users.findById(3L)).thenReturn(Mono.empty());
    StepVerifier.create(catalog.currentAuthorization().map(catalog::toResult).contextWrite(identity(1L)))
        .assertNext(result -> {
          assertThat(result.subject()).isEqualTo("1");
          assertThat(result.roles()).containsExactly("教师");
          assertThat(result.permissions()).containsExactly("view");
          assertThat(result.toString()).doesNotContain("example");
        })
        .verifyComplete();
    StepVerifier.create(service.getIdentityCurrentUser().contextWrite(identity(3L)))
        .expectErrorMessage("用户不存在")
        .verify();
  }

  @Test
  @DisplayName("用户存在但权限目录缺少目标应用时返回应用不存在")
  void missingApplication() {
    when(users.findById(1L)).thenReturn(Mono.just(user(1L, Set.of())));
    UserDependencies missingApplication = new UserDependencies(
        dependencies.roles(), dependencies.apis(), code -> Mono.empty());
    PermissionCheckCatalogService catalog = new PermissionCheckCatalogService(
        new ReactiveIdentityGateway(), users, missingApplication);

    StepVerifier.create(catalog.currentAuthorization().contextWrite(identity(1L)))
        .expectErrorMessage("应用不存在")
        .verify();
  }

  private User user(Long id, Set<Long> roles) {
    return new User(id, "example", "测试", "10000", ACTIVE, roles);
  }

  private Context identity(Long id) {
    return Context.of(CurrentIdentity.class, new CurrentIdentity(id, "course"));
  }
}
