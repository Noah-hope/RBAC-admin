package com.rbac2.webflux;

import static com.rbac2.webflux.service.port.common.ResourceStatus.ACTIVE;
import static com.rbac2.webflux.service.port.common.ResourceStatus.DISABLED;
import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import com.rbac2.webflux.service.fullpower.application.auth.FullPowerPermissionCheckApplicationService;
import com.rbac2.webflux.service.fullpower.application.auth.PermissionCheckCatalogService;
import com.rbac2.webflux.service.fullpower.domain.collaboration.LoginSessionDependencies;
import com.rbac2.webflux.service.fullpower.domain.collaboration.UserDependencies;
import com.rbac2.webflux.service.fullpower.domain.model.Api;
import com.rbac2.webflux.service.fullpower.domain.model.BusinessApplication;
import com.rbac2.webflux.service.fullpower.domain.model.LoginSession;
import com.rbac2.webflux.service.fullpower.domain.model.Permission;
import com.rbac2.webflux.service.fullpower.domain.model.PermissionCatalog;
import com.rbac2.webflux.service.fullpower.domain.model.Role;
import com.rbac2.webflux.service.fullpower.domain.model.RoleHierarchy;
import com.rbac2.webflux.service.fullpower.domain.model.User;
import com.rbac2.webflux.service.fullpower.domain.repository.ApiRepository;
import com.rbac2.webflux.service.fullpower.domain.repository.BusinessApplicationRepository;
import com.rbac2.webflux.service.fullpower.domain.repository.UserRepository;
import com.rbac2.webflux.service.port.auth.TokenService.VerifiedToken;
import com.rbac2.webflux.service.port.common.CurrentIdentity;
import com.rbac2.webflux.service.port.common.ResourceStatus;
import com.rbac2.webflux.service.port.error.BusinessException;
import com.rbac2.webflux.service.port.error.ErrorCode;
import java.time.Instant;
import java.util.List;
import java.util.Set;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import reactor.core.publisher.Flux;
import reactor.core.publisher.Mono;
import reactor.test.StepVerifier;

/** 直接检查高频查询中的会话有效性、权限来源和接口访问资格。 */
class AccessBusinessTest {
  private static final Instant EXPIRY = Instant.parse("2026-01-01T12:00:00Z");
  private static final Instant BEFORE_EXPIRY = EXPIRY.minusMillis(1);
  private static final BusinessApplication COURSES = new BusinessApplication(7L, "courses", ACTIVE);
  private static final VerifiedToken TOKEN = new VerifiedToken(new byte[32], "8", COURSES.code());

  private final UserRepository users = mock(UserRepository.class);
  private final BusinessApplicationRepository applications = mock(BusinessApplicationRepository.class);

  @Test
  @DisplayName("BE-R1-03 会话在到期前一毫秒有效，到期时和到期后一毫秒均失效")
  void sessionExpiry() {
    LoginSession session = activeSession();

    expectAuthenticated(session.authenticate(TOKEN, BEFORE_EXPIRY));
    expectUnauthenticated(session.authenticate(TOKEN, EXPIRY));
    expectUnauthenticated(session.authenticate(TOKEN, EXPIRY.plusMillis(1)));
  }

  @Test
  @DisplayName("BE-R15-02 令牌声明的用户或应用与会话不符时拒绝认证")
  void tokenMismatch() {
    LoginSession session = activeSession();
    VerifiedToken otherUser = new VerifiedToken(TOKEN.hash(), "9", COURSES.code());
    VerifiedToken otherApplication = new VerifiedToken(TOKEN.hash(), "8", "grades");

    expectUnauthenticated(session.authenticate(otherUser, BEFORE_EXPIRY));
    expectUnauthenticated(session.authenticate(otherApplication, BEFORE_EXPIRY));
  }

  @Test
  @DisplayName("BE-R15-02 账号停用期间拒绝原会话，恢复后未过期的原会话可继续使用")
  void accountStatus() {
    LoginSession session = activeSession();
    expectAuthenticated(session.authenticate(TOKEN, BEFORE_EXPIRY));

    when(users.findById(8L)).thenReturn(Mono.just(user(DISABLED)));
    expectUnauthenticated(session.authenticate(TOKEN, BEFORE_EXPIRY));

    when(users.findById(8L)).thenReturn(Mono.just(user(ACTIVE)));
    expectAuthenticated(session.authenticate(TOKEN, BEFORE_EXPIRY));
  }

  @Test
  @DisplayName("BE-R15-02 应用停用期间拒绝原会话，恢复后未过期的原会话可继续使用")
  void applicationStatus() {
    LoginSession session = activeSession();
    expectAuthenticated(session.authenticate(TOKEN, BEFORE_EXPIRY));

    BusinessApplication disabled = new BusinessApplication(COURSES.id(), COURSES.code(), DISABLED);
    when(applications.findById(COURSES.id())).thenReturn(Mono.just(disabled));
    expectUnauthenticated(session.authenticate(TOKEN, BEFORE_EXPIRY));

    when(applications.findById(COURSES.id())).thenReturn(Mono.just(COURSES));
    expectAuthenticated(session.authenticate(TOKEN, BEFORE_EXPIRY));
  }

  @Test
  @DisplayName("BE-R2-02 同一角色可从两条继承路径取得菜单和按钮，不同直接角色不能拼接授权")
  void menuDependency() {
    Role viewer = new Role(1L, "课程查看", ACTIVE, Set.of(), Set.of(21L));
    Role editor = new Role(2L, "课程编辑", ACTIVE, Set.of(), Set.of(22L));
    Role teacher = new Role(3L, "教师", ACTIVE, Set.of(1L, 2L), Set.of());
    RoleHierarchy roles = new RoleHierarchy(List.of(viewer, editor, teacher));
    Permission menu = new Permission(21L, COURSES.id(), null, "course:view", ACTIVE);
    Permission button = new Permission(22L, COURSES.id(), 21L, "course:edit", ACTIVE);
    PermissionCatalog catalog = new PermissionCatalog(COURSES, List.of(menu, button));

    assertThat(roles.effectivePermissions(Set.of(3L), catalog)).containsExactlyInAnyOrder(21L, 22L);
    assertThat(roles.effectivePermissions(Set.of(1L, 2L), catalog)).containsExactly(21L);
  }

  @Test
  @DisplayName("BE-R2-03 任一关联权限生效即可调用，接口清单有序且与单项鉴权一致")
  void apiDecision() {
    Role teacher = new Role(3L, "教师", ACTIVE, Set.of(), Set.of(21L, 22L));
    PermissionCatalog catalog = new PermissionCatalog(COURSES, List.of(
        new Permission(21L, COURSES.id(), null, "course:view", ACTIVE),
        new Permission(22L, COURSES.id(), null, "course:edit", ACTIVE),
        new Permission(23L, COURSES.id(), null, "course:delete", ACTIVE)));
    ApiRepository apis = mock(ApiRepository.class);
    when(apis.findByApplicationId(COURSES.id())).thenReturn(Flux.just(
        new Api(COURSES.id(), "listCourses", Set.of(21L, 22L)),
        new Api(COURSES.id(), "editCourse", Set.of(22L, 23L)),
        new Api(COURSES.id(), "deleteCourse", Set.of(23L)),
        new Api(COURSES.id(), "exportCourses", Set.of())));
    when(users.findById(8L)).thenReturn(Mono.just(user(ACTIVE)));
    UserDependencies dependencies = new UserDependencies(
        () -> Flux.just(teacher), apis, code -> Mono.just(catalog));
    CurrentIdentity identity = new CurrentIdentity(8L, COURSES.code());
    PermissionCheckCatalogService checks = new PermissionCheckCatalogService(
        () -> Mono.just(identity), users, dependencies);
    FullPowerPermissionCheckApplicationService service =
        new FullPowerPermissionCheckApplicationService(checks);

    StepVerifier.create(service.listApiAuthorities())
        .expectNext(List.of("editCourse", "listCourses"))
        .verifyComplete();
    for (String operation : List.of("editCourse", "listCourses")) {
      StepVerifier.create(service.getApiAuthority(operation))
          .expectNext(true)
          .verifyComplete();
    }
    for (String operation : List.of("deleteCourse", "exportCourses", "unknown")) {
      StepVerifier.create(service.getApiAuthority(operation))
          .expectNext(false)
          .verifyComplete();
    }
  }

  /** 会话所属的账号和应用初始均启用。 */
  private LoginSession activeSession() {
    when(users.findById(8L)).thenReturn(Mono.just(user(ACTIVE)));
    when(applications.findById(COURSES.id())).thenReturn(Mono.just(COURSES));
    return new LoginSession(8L, COURSES.id(), EXPIRY)
        .attach(new LoginSessionDependencies(users, applications));
  }

  private User user(ResourceStatus status) {
    return new User(8L, "lin", "林晓", "13000000001", status, Set.of(3L));
  }

  /** 有效会话只返回令牌所属的应用。 */
  private void expectAuthenticated(Mono<BusinessApplication> authentication) {
    StepVerifier.create(authentication)
        .expectNext(COURSES)
        .verifyComplete();
  }

  /** 失效会话只能返回未认证错误，不能返回应用或空结果。 */
  private void expectUnauthenticated(Mono<BusinessApplication> authentication) {
    StepVerifier.create(authentication)
        .expectErrorMatches(error -> error instanceof BusinessException failure
            && failure.getErrorCode() == ErrorCode.UNAUTHENTICATED)
        .verify();
  }
}
