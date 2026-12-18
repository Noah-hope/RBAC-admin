package com.rbac2.unified.service.structured.role;

import com.rbac2.unified.infrastructure.persistence.entity.RoleEntity;
import com.rbac2.unified.infrastructure.persistence.entity.RoleInheritanceEntity;
import com.rbac2.unified.infrastructure.persistence.entity.RolePermissionEntity;
import com.rbac2.unified.infrastructure.persistence.repository.ConstraintMemberJpaRepository;
import com.rbac2.unified.infrastructure.persistence.repository.PermissionJpaRepository;
import com.rbac2.unified.infrastructure.persistence.repository.RoleInheritanceJpaRepository;
import com.rbac2.unified.infrastructure.persistence.repository.RoleJpaRepository;
import com.rbac2.unified.infrastructure.persistence.repository.RolePermissionJpaRepository;
import com.rbac2.unified.infrastructure.persistence.repository.UserRoleJpaRepository;
import com.rbac2.unified.infrastructure.security.ProtectedData;
import com.rbac2.unified.service.port.common.Authorization;
import com.rbac2.unified.service.port.common.PageResult;
import com.rbac2.unified.service.port.common.ResourceStatus;
import com.rbac2.unified.service.port.constraint.TargetType;
import com.rbac2.unified.service.port.error.BusinessException;
import com.rbac2.unified.service.port.role.RoleUseCase;
import com.rbac2.unified.service.port.role.command.ConfigureRoleCommand;
import com.rbac2.unified.service.port.role.query.ListRolesQuery;
import com.rbac2.unified.service.port.role.result.RoleAuthorizationResult;
import com.rbac2.unified.service.port.role.result.RoleResult;
import com.rbac2.unified.service.structured.common.StructuredPages;
import com.rbac2.unified.service.structured.constraint.StructuredConstraints;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import lombok.RequiredArgsConstructor;
import org.hibernate.exception.ConstraintViolationException;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** 管理角色、直接权限与继承关系，在同一事务内检查授权变更。 */
@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
@ConditionalOnProperty(name = "app.backend-strategy", havingValue = "structured", matchIfMissing = true)
public class StructuredRoleService implements RoleUseCase {
  private final Authorization authorization;

  private final RoleJpaRepository roles;
  private final RolePermissionJpaRepository permissions;
  private final PermissionJpaRepository catalog;
  private final RoleInheritanceJpaRepository inheritance;
  private final UserRoleJpaRepository users;
  private final ConstraintMemberJpaRepository members;

  private final StructuredConstraints constraints;
  private final StructuredGrants grants;
  private final ProtectedData protection;

  @Override
  public PageResult<RoleResult> listRoles(ListRolesQuery query) {
    if (!authorization.canAccessApi("listRoles")) {
      throw BusinessException.forbidden("无权执行该操作");
    }
    List<RoleEntity> items = roles.findAll().stream()
        .filter(role -> query.status() == null || query.status() == role.getStatus())
        .filter(role -> StructuredPages.matches(query.keyword(), role.getName(), role.getDescription()))
        .sorted(Comparator.comparing(RoleEntity::getId)).toList();
    PageResult<RoleEntity> page = StructuredPages.page(items, query.page(), query.pageSize());
    List<Long> ids = page.items().stream().map(RoleEntity::getId).toList();
    Map<Long, List<Long>> parents = new HashMap<>();
    Map<Long, List<Long>> direct = new HashMap<>();
    inheritance.findByRoleIdIn(ids).forEach(link ->
        parents.computeIfAbsent(link.getRoleId(), key -> new ArrayList<>()).add(link.getParentRoleId()));
    permissions.findByRoleIdIn(ids).forEach(link ->
        direct.computeIfAbsent(link.getRoleId(), key -> new ArrayList<>()).add(link.getPermissionId()));
    return new PageResult<>(page.page(), page.pageSize(), page.total(), page.items().stream()
        .map(role -> result(role, parents.getOrDefault(role.getId(), List.of()),
            direct.getOrDefault(role.getId(), List.of()))).toList());
  }

  @Override
  public RoleResult getRole(Long id) {
    if (!authorization.canAccessApi("getRole")) {
      throw BusinessException.forbidden("无权执行该操作");
    }
    return result(require(id));
  }

  @Override
  @Transactional
  public RoleResult createRole(ConfigureRoleCommand command) {
    if (!authorization.canAccessApi("createRole")) {
      throw BusinessException.forbidden("无权执行该操作");
    }
    RoleEntity role = new RoleEntity();
    role.setStatus(ResourceStatus.ACTIVE);
    role.setPermissionSetMac(new byte[32]);
    return save(role, command);
  }

  @Override
  @Transactional
  public RoleResult updateRole(Long id, ConfigureRoleCommand command) {
    if (!authorization.canAccessApi("updateRole")) {
      throw BusinessException.forbidden("无权执行该操作");
    }
    return save(require(id), command);
  }

  @Override
  @Transactional
  public RoleResult changeRoleStatus(Long id, ResourceStatus status) {
    if (!authorization.canAccessApi("changeRoleStatus")) {
      throw BusinessException.forbidden("无权执行该操作");
    }
    RoleEntity role = require(id);
    role.setStatus(status);
    constraints.validateRoleChange();
    return result(role);
  }

  @Override
  public RoleAuthorizationResult getRoleAuthorization(Long id, Long applicationId) {
    if (!authorization.canAccessApi("getRoleAuthorization")) {
      throw BusinessException.forbidden("无权执行该操作");
    }
    require(id);
    return new RoleAuthorizationResult(grants.describe(Set.of(id), applicationId, true, true).permissions());
  }

  @Override
  @Transactional
  public void deleteRole(Long id) {
    if (!authorization.canAccessApi("deleteRole")) {
      throw BusinessException.forbidden("无权执行该操作");
    }
    RoleEntity role = require(id);
    RoleResult value = result(role);
    if (users.existsByRoleId(id) || !value.parentRoleIds().isEmpty()
        || inheritance.existsByParentRoleId(id) || members.existsReference(TargetType.UR, id)) {
      throw BusinessException.conflict("请先解除用户、继承关系和约束对角色的引用");
    }
    value.permissionIds().forEach(p -> permissions.deleteById(new RolePermissionEntity.Key(id, p)));
    roles.delete(role);
  }

  /** 新增和修改共用名称校验，允许当前角色保留原名。 */
  private RoleResult save(RoleEntity role, ConfigureRoleCommand command) {
    String name = command.name().strip();
    if (roles.findByName(name).filter(existing -> !existing.getId().equals(role.getId())).isPresent()) {
      throw BusinessException.conflict("角色名称已存在");
    }
    Set<Long> parents = Set.copyOf(command.parentRoleIds());
    Set<Long> direct = Set.copyOf(command.permissionIds());
    grants.requireRoles(parents);
    if (catalog.findAllById(direct).size() != direct.size()) {
      throw BusinessException.notFound("权限不存在");
    }
    RoleResult old = role.getId() == null ? null : result(role);
    role.setName(name);
    role.setDescription(command.description());
    Long id = saveRole(role);
    if (parents.contains(id)) {
      throw BusinessException.conflict("角色不能继承自身");
    }
    List<Long> previous = old == null ? List.of() : old.parentRoleIds();
    List<Long> assigned = old == null ? List.of() : old.permissionIds();
    previous.stream().filter(p -> !parents.contains(p)).forEach(p -> inheritance.deleteById(new RoleInheritanceEntity.Key(id, p)));
    parents.stream().filter(p -> !previous.contains(p)).forEach(p -> inheritance.save(new RoleInheritanceEntity(id, p)));
    assigned.stream().filter(p -> !direct.contains(p)).forEach(p -> permissions.deleteById(new RolePermissionEntity.Key(id, p)));
    direct.stream().filter(p -> !assigned.contains(p)).forEach(p -> permissions.save(new RolePermissionEntity(id, p)));
    role.setPermissionSetMac(protection.permissions(id, direct));
    constraints.validateRoleChange();
    return result(role, command.parentRoleIds(), command.permissionIds());
  }

  /** 并发写入同名角色时，只将角色名称唯一键冲突转换为业务错误。 */
  private Long saveRole(RoleEntity role) {
    try {
      return roles.saveAndFlush(role).getId();
    } catch (DataIntegrityViolationException error) {
      if (error.getCause() instanceof ConstraintViolationException violation
          && ("uq_role_name".equals(violation.getConstraintName())
              || "sys_role.uq_role_name".equals(violation.getConstraintName()))) {
        throw BusinessException.conflict("角色名称已存在");
      }
      throw error;
    }
  }

  private RoleEntity require(Long id) {
    return roles.findById(id).orElseThrow(() -> BusinessException.notFound("角色不存在"));
  }

  private RoleResult result(RoleEntity role) {
    List<Long> ids = List.of(role.getId());
    return result(role, inheritance.findByRoleIdIn(ids).stream().map(RoleInheritanceEntity::getParentRoleId).toList(),
        permissions.findByRoleIdIn(ids).stream().map(RolePermissionEntity::getPermissionId).toList());
  }

  private RoleResult result(RoleEntity role, List<Long> parents, List<Long> direct) {
    protection.verify(role.getPermissionSetMac(), protection.permissions(role.getId(), direct));
    return new RoleResult(role.getId(), role.getStatus(), role.getName(), role.getDescription(),
        parents.stream().sorted().toList(), direct.stream().sorted().toList());
  }
}
