package com.rbac2.unified.infrastructure.fullpower.constraint;

import static com.rbac2.unified.infrastructure.persistence.entity.UserAccount.ACTIVE;

import com.rbac2.unified.infrastructure.persistence.JpaAuthorizationGraph;
import com.rbac2.unified.infrastructure.persistence.JpaAuthorizationGraph.Graph;
import com.rbac2.unified.infrastructure.persistence.entity.BusinessApplication;
import com.rbac2.unified.infrastructure.persistence.entity.Permission;
import com.rbac2.unified.infrastructure.persistence.entity.Role;
import com.rbac2.unified.infrastructure.persistence.entity.UserAccount;
import com.rbac2.unified.infrastructure.persistence.entity.UserRole;
import com.rbac2.unified.infrastructure.persistence.mapper.ApplicationMapper;
import com.rbac2.unified.infrastructure.persistence.mapper.PermissionMapper;
import com.rbac2.unified.infrastructure.persistence.mapper.RoleMapper;
import com.rbac2.unified.infrastructure.persistence.mapper.UserMapper;
import com.rbac2.unified.infrastructure.persistence.mapper.UserRoleMapper;
import com.rbac2.unified.infrastructure.security.AuthorizationIntegrity;
import com.rbac2.unified.infrastructure.security.DataProtection;
import com.rbac2.unified.service.fullpower.domain.gateway.ConstraintAuthorizationGateway;
import com.rbac2.unified.service.fullpower.domain.model.AuthorizationConstraints.Grant;
import com.rbac2.unified.service.fullpower.domain.model.AuthorizationConstraints.Member;
import com.rbac2.unified.service.fullpower.domain.model.AuthorizationConstraints.Subject;
import com.rbac2.unified.service.fullpower.domain.model.AuthorizationRule.Relation;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;
import lombok.RequiredArgsConstructor;
import org.springframework.context.annotation.Profile;
import org.springframework.stereotype.Repository;

/** 通过共享持久化和授权图提供规则校验所需的数据。 */
@Repository
@Profile("fullpower")
@RequiredArgsConstructor
public class JpaConstraintAuthorizationGateway implements ConstraintAuthorizationGateway {
  private final JpaAuthorizationGraph authorizationGraph;
  private final RoleMapper roles;
  private final PermissionMapper permissions;
  private final ApplicationMapper applications;
  private final UserMapper users;
  private final UserRoleMapper assignments;
  private final AuthorizationIntegrity integrity;
  private final DataProtection protection;

  /** 批量读取合法成员，权限名称附带所属应用。 */
  @Override
  public Map<Long, Member> members(Relation relation, List<Long> ids) {
    if (relation == Relation.USER_ROLE) {
      return roles.findAllById(ids).stream().filter(role -> Role.BUSINESS.equals(role.getRoleType()))
          .map(role -> new Member(role.getId(), role.getName(), null, null))
          .collect(Collectors.toMap(Member::id, item -> item));
    }
    List<Permission> entries = permissions.findAllById(ids);
    Map<Long, String> applicationNames = applications.findAllById(
            entries.stream().map(Permission::getApplicationId).distinct().toList()).stream()
        .collect(Collectors.toMap(BusinessApplication::getId, BusinessApplication::getName));
    return entries.stream().map(permission -> new Member(permission.getId(), permission.getName(),
            permission.getApplicationId(), applicationNames.get(permission.getApplicationId())))
        .collect(Collectors.toMap(Member::id, item -> item));
  }

  /** 在本轮校验中复用同一授权图。 */
  @Override
  public Snapshot snapshot() {
    return new ValidationSnapshot(authorizationGraph.load());
  }

  /** 每次校验独享，角色权限规则无需读取用户。 */
  @RequiredArgsConstructor
  private final class ValidationSnapshot implements Snapshot {
    private final Graph graph;
    private List<Grant> userRoles;

    private List<Grant> usersWithRoles() {
      if (userRoles == null) {
        userRoles = userGrants(graph);
      }
      return userRoles;
    }

    /** 分别提供有效用户角色或权限的直接持有角色。 */
    @Override
    public List<Subject> holders(Relation relation, long memberId) {
      if (relation == Relation.USER_ROLE) {
        return usersWithRoles().stream().filter(grant -> grant.members().contains(memberId))
            .map(Grant::subject).toList();
      }
      return graph.roles().values().stream()
          .filter(role -> graph.direct().getOrDefault(role.getId(), Set.of()).contains(memberId))
          .sorted(Comparator.comparingLong(Role::getId)).map(JpaConstraintAuthorizationGateway.this::subject).toList();
    }

    /** 读取组规则依赖的有效授权，互斥额外检查角色继承配置。 */
    @Override
    public List<Grant> grants(Relation relation, boolean includeConfiguredInheritance) {
      if (relation == Relation.USER_ROLE && !includeConfiguredInheritance) {
        return usersWithRoles();
      }
      List<Role> businessRoles = graph.roles().values().stream()
          .filter(role -> Role.BUSINESS.equals(role.getRoleType()))
          .sorted(Comparator.comparingLong(Role::getId)).toList();
      if (relation == Relation.ROLE_PERMISSION) {
        return businessRoles.stream()
            .map(role -> new Grant(subject(role), graph.effective().sources(List.of(role.getId())).keySet())).toList();
      }
      List<Grant> grants = new ArrayList<>(usersWithRoles());
      businessRoles.stream().map(role -> new Grant(subject(role), graph.effective().ancestors(List.of(role.getId()), false)))
          .forEach(grants::add);
      return grants;
    }
  }

  private List<Grant> userGrants(Graph graph) {
    List<UserAccount> enabled = users.findAll().stream()
        .filter(user -> user.getDeletedAt() == null && ACTIVE.equals(user.getStatus()))
        .sorted(Comparator.comparingLong(UserAccount::getId)).toList();
    Map<Long, List<Long>> direct = assignments.findByUserIdIn(enabled.stream().map(UserAccount::getId).toList())
        .stream().collect(Collectors.groupingBy(UserRole::getUserId,
            Collectors.mapping(UserRole::getRoleId, Collectors.toList())));
    List<Grant> grants = new ArrayList<>();
    for (UserAccount user : enabled) {
      List<Long> assigned = direct.getOrDefault(user.getId(), List.of());
      integrity.verifyUser(user, assigned);
      Set<Long> effective = graph.effective().ancestors(assigned, true);
      if (!effective.isEmpty()) {
        grants.add(new Grant(new Subject(user.getId(), protection.name(user), user.getDepartmentId()), effective));
      }
    }
    return grants;
  }

  private Subject subject(Role role) {
    return new Subject(role.getId(), role.getName(), null);
  }
}
