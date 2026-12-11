package com.rbac2.unified.service.structured.role;

import com.rbac2.unified.infrastructure.persistence.JpaAuthorizationGraph;
import com.rbac2.unified.infrastructure.persistence.JpaAuthorizationGraph.Graph;
import com.rbac2.unified.infrastructure.persistence.entity.Permission;
import com.rbac2.unified.infrastructure.persistence.entity.Role;
import com.rbac2.unified.infrastructure.persistence.entity.UserAccount;
import com.rbac2.unified.infrastructure.persistence.mapper.UserMapper;
import com.rbac2.unified.infrastructure.persistence.mapper.UserRoleMapper;
import com.rbac2.unified.infrastructure.security.AuthorizationIntegrity;
import com.rbac2.unified.service.port.role.result.EffectivePermissionResult;
import com.rbac2.unified.service.port.role.result.RoleApplicationSummaryResult;
import com.rbac2.unified.service.port.role.result.RoleDetailsResult;
import com.rbac2.unified.service.port.role.result.RoleRefResult;
import com.rbac2.unified.service.port.role.result.RoleSummaryResult;
import java.util.ArrayDeque;
import java.util.Collection;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import java.util.TreeSet;
import java.util.stream.Collectors;
import lombok.RequiredArgsConstructor;
import org.springframework.context.annotation.Profile;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * 角色继承与有效权限计算：一次操作加载一份关系图，在内存中沿继承链求有效权限和权限来源。
 *
 * <p>不缓存跨请求的授权结果，保证授权变化后下一次请求立即生效。
 */
@Service
@Profile("structured")
@Transactional(readOnly = true)
@RequiredArgsConstructor
public class RolePermissionService {

  private final JpaAuthorizationGraph authorizationGraph;

  private final UserMapper users;

  private final UserRoleMapper assignments;
  private final AuthorizationIntegrity integrity;

  /** 加载当前角色、权限与继承关系。 */
  public Graph load() {
    return authorizationGraph.load();
  }

  /**
   * 一个用户的有效授权。
   *
   * @param graph 计算所用的关系图
   * @param roleIds 用户直接分配的角色 ID，升序；停用用户为空
   * @param sources 有效权限 ID 到提供该权限的角色 ID（沿继承链直接授予它的角色）
   */
  public record UserPermissions(Graph graph, List<Long> roleIds, Map<Long, Set<Long>> sources) {}

  /**
   * 计算单个用户的有效授权。
   *
   * @param userId 用户 ID
   * @return 用户的有效授权
   */
  public UserPermissions forUser(long userId) {
    return forUsers(load(), List.of(userId)).get(userId);
  }

  /**
   * 批量计算多个用户的有效授权。停用的用户视为没有任何角色。
   *
   * @param graph 关系图
   * @param userIds 用户 ID
   * @return 用户 ID 到有效授权，每个传入 ID 都有对应项
   */
  public Map<Long, UserPermissions> forUsers(Graph graph, Collection<Long> userIds) {
    if (userIds.isEmpty()) {
      return Map.of();
    }
    Map<Long, UserAccount> active = users.findAllById(userIds).stream()
        .filter(user -> UserAccount.ACTIVE.equals(user.getStatus()) && user.getDeletedAt() == null)
        .collect(Collectors.toMap(UserAccount::getId, user -> user));
    Map<Long, List<Long>> assigned =
        assignments.findByUserIdIn(userIds).stream()
            .collect(
                Collectors.groupingBy(
                    a -> a.getUserId(), Collectors.mapping(a -> a.getRoleId(), Collectors.toList())));
    Map<Long, UserPermissions> result = new HashMap<>();
    for (Long id : userIds) {
      UserAccount user = active.get(id);
      List<Long> ids = List.of();
      if (user != null) {
        List<Long> direct = assigned.getOrDefault(id, List.of());
        integrity.verifyUser(user, direct);
        ids = direct.stream().filter(graph::enabledRole).sorted().toList();
      }
      result.put(id, new UserPermissions(graph, ids, sources(graph, ids)));
    }
    return result;
  }

  /**
   * 求给定角色及其全部祖先角色（被继承的角色）。
   *
   * @param graph 关系图
   * @param roleIds 起点角色 ID
   * @return 起点角色和全部祖先角色 ID，升序
   */
  public Set<Long> ancestors(Graph graph, Collection<Long> roleIds) {
    TreeSet<Long> visited = new TreeSet<>();
    ArrayDeque<Long> pending = new ArrayDeque<>(roleIds);
    while (!pending.isEmpty()) {
      Long id = pending.removeFirst();
      if (visited.add(id)) {
        pending.addAll(graph.parents().getOrDefault(id, Set.of()));
      }
    }
    return visited;
  }

  /**
   * 求给定角色及其全部后代角色（直接或间接继承它的角色），用于判断循环继承和受影响用户。
   *
   * @param graph 关系图
   * @param roleId 起点角色 ID
   * @return 起点角色和全部后代角色 ID，升序
   */
  public Set<Long> descendants(Graph graph, long roleId) {
    Map<Long, Set<Long>> children = new HashMap<>();
    graph.parents().forEach(
        (child, parents) ->
            parents.forEach(
                parent -> children.computeIfAbsent(parent, id -> new TreeSet<>()).add(child)));
    TreeSet<Long> visited = new TreeSet<>();
    ArrayDeque<Long> pending = new ArrayDeque<>();
    pending.add(roleId);
    while (!pending.isEmpty()) {
      Long id = pending.removeFirst();
      if (visited.add(id)) {
        pending.addAll(children.getOrDefault(id, Set.of()));
      }
    }
    return visited;
  }

  /** 由启用角色出发沿保持启用的路径计算可达角色。 */
  public Set<Long> enabledAncestors(Graph graph, Collection<Long> roleIds) {
    return graph.enabledAncestors(roleIds);
  }

  /** 状态、所属应用及父菜单共同决定是否可用。 */
  public boolean available(Graph graph, long permissionId) {
    return graph.available(permissionId);
  }

  /** 返回有效权限及其来源角色。 */
  public Map<Long, Set<Long>> sources(Graph graph, Collection<Long> roleIds) {
    return graph.sources(roleIds);
  }

  /**
   * 计算单个角色的有效权限 ID（直接授予加继承所得）。
   *
   * @param graph 关系图
   * @param roleId 角色 ID
   * @return 有效权限 ID，升序
   */
  public Set<Long> effectiveIds(Graph graph, long roleId) {
    return sources(graph, List.of(roleId)).keySet();
  }

  /**
   * 把角色 ID 转换为带名称的引用。
   *
   * @param graph 关系图
   * @param ids 角色 ID
   * @return 按 ID 升序的角色引用
   */
  public List<RoleRefResult> references(Graph graph, Collection<Long> ids) {
    return ids.stream()
        .sorted()
        .map(id -> new RoleRefResult(id, graph.roles().get(id).getName()))
        .toList();
  }

  /**
   * 角色直接继承的角色。
   *
   * @param graph 关系图
   * @param roleId 角色 ID
   * @return 父角色引用，升序
   */
  public List<RoleRefResult> parents(Graph graph, long roleId) {
    return references(graph, graph.parents().getOrDefault(roleId, Set.of()));
  }

  /**
   * 直接继承该角色的角色。
   *
   * @param graph 关系图
   * @param roleId 角色 ID
   * @return 子角色引用，升序
   */
  public List<RoleRefResult> children(Graph graph, long roleId) {
    return references(
        graph,
        graph.parents().entrySet().stream()
            .filter(e -> e.getValue().contains(roleId))
            .map(Map.Entry::getKey)
            .toList());
  }

  /**
   * 角色的有效权限明细，标出获得方式：只直接授予为 DIRECT，只来自继承为 INHERITED，两者都有为 BOTH。
   *
   * @param graph 关系图
   * @param roleId 角色 ID
   * @return 按权限 ID 升序的有效权限
   */
  public List<EffectivePermissionResult> effective(Graph graph, long roleId) {
    Set<Long> direct = graph.direct().getOrDefault(roleId, Set.of());
    Map<Long, Set<Long>> inherited = sources(graph, graph.parents().getOrDefault(roleId, Set.of()));
    Map<Long, Set<Long>> all = sources(graph, List.of(roleId));
    return all.entrySet().stream()
        .map(
            entry -> {
              Permission p = graph.permissions().get(entry.getKey());
              String acquisition =
                  direct.contains(p.getId())
                      ? inherited.containsKey(p.getId()) ? "BOTH" : "DIRECT"
                      : "INHERITED";
              return new EffectivePermissionResult(
                  p.getId(),
                  p.getApplicationId(),
                  p.getName(),
                  p.getCode(),
                  p.getType(),
                  p.getParentId(),
                  acquisition,
                  references(graph, entry.getValue()));
            })
        .toList();
  }

  /**
   * 预览尚未保存的角色的有效权限，用于新建角色申请的审核页面。
   *
   * <p>来源角色只列出被继承的角色，因为待建角色本身还没有 ID。
   *
   * @param graph 关系图
   * @param direct 待建角色直接授予的权限 ID
   * @param parents 待建角色继承的角色 ID
   * @return 按权限 ID 升序的有效权限
   */
  public List<EffectivePermissionResult> preview(Graph graph, Set<Long> direct, List<Long> parents) {
    Map<Long, Set<Long>> inherited = sources(graph, parents);
    TreeSet<Long> ids = new TreeSet<>(inherited.keySet());
    ids.addAll(direct);
    return ids.stream()
        .map(
            id -> {
              Permission p = graph.permissions().get(id);
              String acquisition =
                  direct.contains(id) ? inherited.containsKey(id) ? "BOTH" : "DIRECT" : "INHERITED";
              return new EffectivePermissionResult(
                  p.getId(),
                  p.getApplicationId(),
                  p.getName(),
                  p.getCode(),
                  p.getType(),
                  p.getParentId(),
                  acquisition,
                  references(graph, inherited.getOrDefault(id, Set.of())));
            })
        .toList();
  }

  /**
   * 按应用统计权限数量。
   *
   * @param graph 关系图
   * @param permissionIds 权限 ID
   * @return 按应用 ID 升序的统计
   */
  public List<RoleApplicationSummaryResult> applications(Graph graph, Set<Long> permissionIds) {
    TreeMap<Long, Long> counts = new TreeMap<>();
    permissionIds.forEach(
        id -> counts.merge(graph.permissions().get(id).getApplicationId(), 1L, Long::sum));
    return counts.entrySet().stream()
        .map(
            e ->
                new RoleApplicationSummaryResult(
                    e.getKey(), graph.applications().get(e.getKey()).getName(), e.getValue()))
        .toList();
  }

  /**
   * 角色列表中的一行摘要。
   *
   * @param graph 关系图
   * @param role 角色
   * @return 角色摘要，包含继承关系和权限数量
   */
  public RoleSummaryResult summary(Graph graph, Role role) {
    Set<Long> effective = effectiveIds(graph, role.getId());
    return new RoleSummaryResult(
        role.getId(),
        role.getName(),
        role.getDescription(),
        applications(graph, effective),
        role.getRoleType(),
        parents(graph, role.getId()),
        children(graph, role.getId()),
        graph.direct().getOrDefault(role.getId(), Set.of()).size(),
        effective.size(), role.getStatus());
  }

  /**
   * 角色详情。
   *
   * @param graph 关系图
   * @param role 角色
   * @param assignedUserCount 直接分配该角色的用户数
   * @return 角色详情，包含直接权限和有效权限明细
   */
  public RoleDetailsResult details(Graph graph, Role role, long assignedUserCount) {
    List<EffectivePermissionResult> permissions = effective(graph, role.getId());
    Set<Long> ids = permissions.stream().map(EffectivePermissionResult::id).collect(Collectors.toSet());
    List<Long> direct = graph.direct().getOrDefault(role.getId(), Set.of()).stream().sorted().toList();
    return new RoleDetailsResult(
        role.getId(),
        role.getName(),
        role.getDescription(),
        applications(graph, ids),
        role.getRoleType(),
        parents(graph, role.getId()),
        children(graph, role.getId()),
        direct.size(),
        ids.size(),
        direct,
        permissions,
        assignedUserCount);
  }
}
