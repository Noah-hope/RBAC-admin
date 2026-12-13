package com.rbac2.unified.infrastructure.ddd;

import static java.util.stream.Collectors.*;

import com.rbac2.unified.infrastructure.persistence.entity.RoleInheritance;
import com.rbac2.unified.infrastructure.persistence.entity.RolePermission;
import com.rbac2.unified.infrastructure.persistence.mapper.RoleInheritanceMapper;
import com.rbac2.unified.infrastructure.persistence.mapper.RoleMapper;
import com.rbac2.unified.infrastructure.persistence.mapper.RolePermissionMapper;
import com.rbac2.unified.infrastructure.security.AuthorizationIntegrity;
import com.rbac2.unified.service.ddd.domain.model.DomainPage;
import com.rbac2.unified.service.ddd.domain.model.ResourceStatus;
import com.rbac2.unified.service.ddd.domain.model.Role;
import com.rbac2.unified.service.ddd.domain.model.RoleHierarchy;
import com.rbac2.unified.service.ddd.domain.model.RoleType;
import com.rbac2.unified.service.ddd.domain.repository.RoleRepository;
import com.rbac2.unified.service.shared.ManagementFailure;
import java.util.Collection;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import lombok.RequiredArgsConstructor;
import org.springframework.context.annotation.Profile;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Component;

/**
 * 角色聚合的数据组装：一个角色聚合对应 sys_role、sys_role_permission、sys_role_inheritance 三张表。
 *
 * <p>领域对象与持久化实体的映射在这里完成，领域层不依赖持久化类型。
 */
@Component
@Profile("ddd")
@RequiredArgsConstructor
public class RoleData implements RoleRepository {

  /** 角色名称唯一约束名，与 V1__init_rbac1.sql 中的 uq_role_name 一致。 */
  private static final String ROLE_NAME_CONSTRAINT = "uq_role_name";
  private final RoleMapper roles;
  private final com.rbac2.unified.infrastructure.persistence.mapper.ConstraintMemberMapper ruleMembers;
  private final RolePermissionMapper grants;
  private final RoleInheritanceMapper inheritance;
  private final AuthorizationIntegrity integrity;

  /** 按 ID 加载角色聚合，包括直接权限和父角色。 */
  public Optional<Role> findById(long id) {
    return roles.findById(id).map(po -> toDomain(List.of(po)).getFirst());
  }

  /** 按 ID 加悲观写锁加载角色聚合。 */
  public Optional<Role> findForUpdate(long id) {
    return roles.findRoleForUpdate(id).map(po -> toDomain(List.of(po)).getFirst());
  }

  /** 按角色类型加载预置管理员角色聚合。 */
  public Optional<Role> findByType(RoleType type) {
    return Optional.ofNullable(roles.findByRoleType(type.name()))
        .map(po -> toDomain(List.of(po)).getFirst());
  }

  /** 加载全部角色聚合；关联表各读一次，避免逐个角色查询。 */
  public List<Role> findAll() {
    Map<Long, Set<Long>> direct =
        grants.findAll().stream()
            .collect(
                groupingBy(
                    RolePermission::getRoleId,
                    mapping(RolePermission::getPermissionId, toSet())));
    Map<Long, Set<Long>> parents =
        inheritance.findAll().stream()
            .collect(
                groupingBy(
                    RoleInheritance::getRoleId,
                    mapping(RoleInheritance::getInheritedRoleId, toSet())));
    return roles.findAll().stream().map(po -> toDomain(po, direct, parents)).toList();
  }

  /** 按名称关键字和角色类型分页查询，页码从 1 开始；类型为 null 时不按类型过滤。 */
  public DomainPage<Role> search(String keyword, RoleType type, int page, int pageSize) {
    Page<com.rbac2.unified.infrastructure.persistence.entity.Role> found =
        roles.searchRoles(
            keyword, type == null ? null : type.name(), PageRequest.of(page - 1, pageSize));
    return new DomainPage<>(toDomain(found.getContent()), found.getTotalElements());
  }

  /**
   * 按聚合整体保存角色：新角色保存后回填 ID，权限和父角色关联只增删发生变化的记录。
   */
  public void save(Role role) {
    com.rbac2.unified.infrastructure.persistence.entity.Role po =
        role.getId() == null
            ? newRolePo(role.getType())
            : roles.findById(role.getId()).orElseThrow();
    po.setName(role.getName());
    po.setDescription(role.getDescription());
    po.setStatus(role.getStatus().name());
    saveRoleRow(po);
    if (role.getId() == null) {
      role.assignId(po.getId());
    }

    Set<Long> wantedPermissions = role.getDirectPermissionIds();
    List<RolePermission> currentGrants = grants.findByRoleIdOrderByPermissionIdAsc(role.getId());
    Set<Long> currentPermissions =
        currentGrants.stream().map(RolePermission::getPermissionId).collect(toSet());
    grants.deleteAll(
        currentGrants.stream()
            .filter(g -> !wantedPermissions.contains(g.getPermissionId()))
            .toList());
    grants.saveAll(
        wantedPermissions.stream()
            .filter(id -> !currentPermissions.contains(id))
            .map(id -> {
              RolePermission row = new RolePermission();
              row.setRoleId(role.getId());
              row.setPermissionId(id);
              return row;
            })
            .toList());
    integrity.signRole(po);

    Set<Long> wantedParents = role.getParentRoleIds();
    List<RoleInheritance> currentLinks = inheritance.findByRoleId(role.getId());
    Set<Long> currentParents =
        currentLinks.stream().map(RoleInheritance::getInheritedRoleId).collect(toSet());
    inheritance.deleteAll(
        currentLinks.stream()
            .filter(l -> !wantedParents.contains(l.getInheritedRoleId()))
            .toList());
    inheritance.saveAll(
        wantedParents.stream()
            .filter(id -> !currentParents.contains(id))
            .map(id -> {
              RoleInheritance row = new RoleInheritance();
              row.setRoleId(role.getId());
              row.setInheritedRoleId(id);
              return row;
            })
            .toList());
  }

  /** 查询角色作为约束成员的引用。 */
  @Override
  public boolean referencedByRule(long id) {
    return ruleMembers.existsByRoleId(id);
  }

  /** 删除角色及其直接权限关联。 */
  public void delete(Role role) {
    grants.deleteAll(grants.findByRoleIdOrderByPermissionIdAsc(role.getId()));
    roles.deleteById(role.getId());
  }

  /**
   * 保存角色行，并把角色名称唯一约束冲突就地转换为业务错误。
   *
   * <p>修改名称时 UPDATE 在事务提交时才执行，因此这里用 saveAndFlush 在当前方法内触发约束检查。
   */
  private void saveRoleRow(com.rbac2.unified.infrastructure.persistence.entity.Role po) {
    try {
      roles.saveAndFlush(po);
    } catch (DataIntegrityViolationException error) {
      String message = String.valueOf(error.getMostSpecificCause().getMessage());
      if (message.toLowerCase(Locale.ROOT).contains(ROLE_NAME_CONSTRAINT)) {
        throw new ManagementFailure(ManagementFailure.Reason.DUPLICATE, "该角色名称已存在。");
      }
      throw error;
    }
  }

  /** 创建新角色行；角色类型只在创建时写入，之后不随名称和说明更新。 */
  private static com.rbac2.unified.infrastructure.persistence.entity.Role newRolePo(RoleType type) {
    com.rbac2.unified.infrastructure.persistence.entity.Role po = new com.rbac2.unified.infrastructure.persistence.entity.Role();
    po.setRoleType(type.name());
    return po;
  }

  /** 批量重建角色聚合：按角色 ID 一次查出直接权限和父角色关联。 */
  private List<Role> toDomain(Collection<com.rbac2.unified.infrastructure.persistence.entity.Role> pos) {
    List<Long> ids = pos.stream().map(com.rbac2.unified.infrastructure.persistence.entity.Role::getId).toList();
    Map<Long, Set<Long>> direct =
        grants.findByRoleIdIn(ids).stream()
            .collect(
                groupingBy(
                    RolePermission::getRoleId,
                    mapping(RolePermission::getPermissionId, toSet())));
    Map<Long, Set<Long>> parents =
        inheritance.findByRoleIdIn(ids).stream()
            .collect(
                groupingBy(
                    RoleInheritance::getRoleId,
                    mapping(RoleInheritance::getInheritedRoleId, toSet())));
    return pos.stream().map(po -> toDomain(po, direct, parents)).toList();
  }

  /** 用角色行和预先分组好的关联数据重建单个角色聚合，没有关联时使用空集合。 */
  private Role toDomain(
      com.rbac2.unified.infrastructure.persistence.entity.Role po, Map<Long, Set<Long>> direct, Map<Long, Set<Long>> parents) {
    Set<Long> permissionIds = direct.getOrDefault(po.getId(), Set.of());
    integrity.verifyRole(po, permissionIds);
    return new Role(
        po.getId(),
        po.getName(),
        po.getDescription(),
        RoleType.valueOf(po.getRoleType()),
        permissionIds,
        parents.getOrDefault(po.getId(), Set.of()), ResourceStatus.valueOf(po.getStatus()));
  }
  /** 由持久化数据重建当前角色继承图，规则由领域对象执行。 */
  public RoleHierarchy loadHierarchy() {
    return RoleHierarchy.of(findAll());
  }
}
