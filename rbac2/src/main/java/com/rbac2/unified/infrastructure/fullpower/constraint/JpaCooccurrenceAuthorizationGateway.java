package com.rbac2.unified.infrastructure.fullpower.constraint;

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
import com.rbac2.unified.service.fullpower.domain.constraint.CooccurrenceAuthorizationGateway;
import com.rbac2.unified.service.fullpower.domain.constraint.CooccurrenceRule.Relation;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Function;
import java.util.stream.Collectors;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Repository;
import static com.rbac2.unified.infrastructure.persistence.entity.UserAccount.ACTIVE;

/** 通过共享持久化和有效授权图提供共现启用所需的快照。 */
@Repository
@RequiredArgsConstructor
public class JpaCooccurrenceAuthorizationGateway implements CooccurrenceAuthorizationGateway {
  private final JpaAuthorizationGraph authorizationGraph;
  private final RoleMapper roles;
  private final PermissionMapper permissions;
  private final ApplicationMapper applications;
  private final UserMapper users;
  private final UserRoleMapper assignments;
  private final AuthorizationIntegrity integrity;
  private final DataProtection protection;

  /** 批量查询合法成员，权限名称附带所属应用。 */
  @Override
  public Map<Long, Member> members(Relation relation, List<Long> ids) {
    if (relation == Relation.USER_ROLE) {
      return roles.findAllById(ids).stream()
          .filter(role -> Role.BUSINESS.equals(role.getRoleType()))
          .map(role -> new Member(role.getId(), role.getName(), null, null))
          .collect(Collectors.toMap(Member::id, Function.identity()));
    }
    List<Permission> entries = permissions.findAllById(ids);
    Map<Long, String> applicationNames = applications.findAllById(
            entries.stream().map(Permission::getApplicationId).distinct().toList()).stream()
        .collect(Collectors.toMap(BusinessApplication::getId, BusinessApplication::getName));
    return entries.stream().map(permission -> new Member(permission.getId(), permission.getName(),
            permission.getApplicationId(), applicationNames.get(permission.getApplicationId())))
        .collect(Collectors.toMap(Member::id, Function.identity()));
  }

  /** 按关系查找当前拥有依赖项的用户或业务角色。 */
  @Override
  public List<Subject> holders(Relation relation, long dependentMemberId) {
    Graph graph = authorizationGraph.load();
    return relation == Relation.USER_ROLE ? userHolders(graph, dependentMemberId)
        : roleHolders(graph, dependentMemberId);
  }

  /** 校验直接分配的签名，再沿启用的继承链求有效角色。 */
  private List<Subject> userHolders(Graph graph, long dependentMemberId) {
    List<UserAccount> enabled = users.findAll().stream()
        .filter(user -> user.getDeletedAt() == null && ACTIVE.equals(user.getStatus()))
        .sorted(Comparator.comparingLong(UserAccount::getId)).toList();
    Map<Long, List<Long>> direct = assignments.findByUserIdIn(enabled.stream().map(UserAccount::getId).toList())
        .stream().collect(Collectors.groupingBy(UserRole::getUserId,
            Collectors.mapping(UserRole::getRoleId, Collectors.toList())));
    List<Subject> holders = new ArrayList<>();
    for (UserAccount user : enabled) {
      List<Long> roles = direct.getOrDefault(user.getId(), List.of());
      integrity.verifyUser(user, roles);
      Set<Long> effective = graph.enabledAncestors(roles);
      if (effective.contains(dependentMemberId)) {
        holders.add(new Subject(user.getId(), protection.name(user), effective));
      }
    }
    return holders;
  }

  /** 取业务角色直接配置及继承得到的有效权限。 */
  private List<Subject> roleHolders(Graph graph, long dependentMemberId) {
    List<Subject> holders = new ArrayList<>();
    List<Role> businessRoles = graph.roles().values().stream()
        .filter(role -> Role.BUSINESS.equals(role.getRoleType()))
        .sorted(Comparator.comparingLong(Role::getId)).toList();
    for (Role role : businessRoles) {
      Set<Long> effective = graph.sources(List.of(role.getId())).keySet();
      if (effective.contains(dependentMemberId)) {
        holders.add(new Subject(role.getId(), role.getName(), effective));
      }
    }
    return holders;
  }
}
