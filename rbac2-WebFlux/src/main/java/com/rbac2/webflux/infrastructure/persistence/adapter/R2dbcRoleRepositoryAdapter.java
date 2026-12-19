package com.rbac2.webflux.infrastructure.persistence.adapter;

import com.rbac2.webflux.infrastructure.persistence.entity.RoleEntity;
import com.rbac2.webflux.infrastructure.persistence.entity.RoleInheritanceEntity;
import com.rbac2.webflux.infrastructure.persistence.entity.RolePermissionEntity;
import com.rbac2.webflux.infrastructure.persistence.repository.RoleR2dbcRepository;
import com.rbac2.webflux.infrastructure.security.ProtectedData;
import com.rbac2.webflux.service.fullpower.domain.model.Role;
import com.rbac2.webflux.service.fullpower.domain.repository.RoleRepository;
import java.util.Collection;
import java.util.Map;
import java.util.Set;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Repository;
import reactor.core.publisher.Flux;

/** 批量还原角色、继承边和直接权限。 */
@Repository
@RequiredArgsConstructor
public class R2dbcRoleRepositoryAdapter implements RoleRepository {
  private final RoleR2dbcRepository role;
  private final ProtectedData protection;

  /** 同一事务连接依次读取关联和角色，避免逐角色访问数据库。 */
  @Override
  public Flux<Role> findAll() {
    return role.findInheritance()
        .collectMultimap(RoleInheritanceEntity::roleId, RoleInheritanceEntity::parentRoleId)
        .flatMapMany(this::loadRolesWithGrants);
  }

  /** 收齐直接授权后再读角色，保留没有父角色或直接权限的记录。 */
  private Flux<Role> loadRolesWithGrants(Map<Long, Collection<Long>> parentIdsByRole) {
    return role.findGrants()
        .collectMultimap(RolePermissionEntity::roleId, RolePermissionEntity::permissionId)
        .flatMapMany(permissionIdsByRole -> role.findAll()
            .map(row -> restore(row, parentIdsByRole, permissionIdsByRole)));
  }

  /** 对完整直接权限集合验签，不提前按应用、状态过滤。 */
  private Role restore(
      RoleEntity row,
      Map<Long, Collection<Long>> parentIdsByRole,
      Map<Long, Collection<Long>> permissionIdsByRole) {
    Collection<Long> parentIds = parentIdsByRole.getOrDefault(row.id(), Set.of());
    Collection<Long> permissionIds = permissionIdsByRole.getOrDefault(row.id(), Set.of());
    protection.verify(row.permissionSetMac(), protection.permissions(row.id(), permissionIds));
    return new Role(row.id(), row.name(), row.status(), Set.copyOf(parentIds), Set.copyOf(permissionIds));
  }
}
