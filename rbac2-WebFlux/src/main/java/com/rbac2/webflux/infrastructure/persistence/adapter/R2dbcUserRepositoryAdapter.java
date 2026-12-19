package com.rbac2.webflux.infrastructure.persistence.adapter;

import com.rbac2.webflux.infrastructure.persistence.entity.UserEntity;
import com.rbac2.webflux.infrastructure.persistence.repository.UserR2dbcRepository;
import com.rbac2.webflux.infrastructure.security.ProtectedData;
import com.rbac2.webflux.service.fullpower.domain.model.User;
import com.rbac2.webflux.service.fullpower.domain.repository.UserRepository;
import java.util.Set;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Repository;
import reactor.core.publisher.Mono;

/** 用户资料和直接角色通过两次验签后才还原用户。 */
@Repository
@RequiredArgsConstructor
public class R2dbcUserRepositoryAdapter implements UserRepository {
  private final UserR2dbcRepository user;
  private final ProtectedData protection;

  /** 用户与直接角色在同一只读事务内读取。 */
  @Override
  public Mono<User> findById(Long id) {
    return user.findById(id)
        .flatMap(row -> user.findRoleIds(id)
            .collectList()
            .map(roleIds -> restore(row, Set.copyOf(roleIds))));
  }

  /** 严格沿用 MVC 的资料、关系签名和密文格式。 */
  private User restore(UserEntity row, Set<Long> roleIds) {
    protection.verify(row.profileMac(), protection.profile(row));
    protection.verify(row.roleSetMac(), protection.roles(row.id(), roleIds));
    return new User(row.id(), row.username(), protection.decrypt(row.nameCiphertext()),
        protection.decrypt(row.phoneCiphertext()), row.status(), roleIds);
  }
}
