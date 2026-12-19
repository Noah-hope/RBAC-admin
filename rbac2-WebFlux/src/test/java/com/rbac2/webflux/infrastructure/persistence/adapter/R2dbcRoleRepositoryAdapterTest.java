package com.rbac2.webflux.infrastructure.persistence.adapter;

import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.rbac2.webflux.infrastructure.persistence.entity.RoleEntity;
import com.rbac2.webflux.infrastructure.persistence.entity.RoleInheritanceEntity;
import com.rbac2.webflux.infrastructure.persistence.entity.RolePermissionEntity;
import com.rbac2.webflux.infrastructure.persistence.repository.RoleR2dbcRepository;
import com.rbac2.webflux.infrastructure.security.ProtectedData;
import com.rbac2.webflux.service.fullpower.domain.model.Role;
import com.rbac2.webflux.service.port.common.ResourceStatus;
import java.time.Duration;
import java.util.Set;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import reactor.test.StepVerifier;
import reactor.test.publisher.TestPublisher;

/** 使用可控数据流验证同一事务连接上的查询顺序。 */
class R2dbcRoleRepositoryAdapterTest {
  private final RoleR2dbcRepository repository = mock(RoleR2dbcRepository.class);
  private final ProtectedData protection = mock(ProtectedData.class);
  private final R2dbcRoleRepositoryAdapter adapter = new R2dbcRoleRepositoryAdapter(repository, protection);
  private final TestPublisher<RoleInheritanceEntity> inheritance = TestPublisher.create();
  private final TestPublisher<RolePermissionEntity> grants = TestPublisher.create();
  private final TestPublisher<RoleEntity> roles = TestPublisher.create();

  @BeforeEach
  void setUpQueries() {
    when(repository.findInheritance()).thenReturn(inheritance.flux());
    when(repository.findGrants()).thenReturn(grants.flux());
    when(repository.findAll()).thenReturn(roles.flux());
  }

  @Test
  @DisplayName("继承关系和直接授权分别读取完成后才加载角色，保留无关联的角色")
  void readInSequence() {
    StepVerifier.create(adapter.findAll())
        .then(() -> inheritance.next(new RoleInheritanceEntity(1L, 2L)))
        .then(grants::assertNoSubscribers)
        .then(inheritance::complete)
        .then(() -> grants.next(new RolePermissionEntity(1L, 3L)))
        .then(roles::assertNoSubscribers)
        .then(grants::complete)
        .then(() -> roles.emit(
            new RoleEntity(1L, "教师", ResourceStatus.ACTIVE, new byte[32]),
            new RoleEntity(2L, "职工", ResourceStatus.ACTIVE, new byte[32])))
        .expectNext(new Role(1L, "教师", ResourceStatus.ACTIVE, Set.of(2L), Set.of(3L)))
        .expectNext(new Role(2L, "职工", ResourceStatus.ACTIVE, Set.of(), Set.of()))
        .expectComplete()
        .verify(Duration.ofSeconds(5));
  }

  @Test
  @DisplayName("读取直接授权时取消订阅，不再启动角色查询")
  void cancelWhileLoadingGrants() {
    StepVerifier.create(adapter.findAll())
        .then(inheritance::complete)
        .then(grants::assertSubscribers)
        .thenCancel()
        .verify(Duration.ofSeconds(5));
    grants.assertCancelled();
    verify(repository, never()).findAll();
  }
}
