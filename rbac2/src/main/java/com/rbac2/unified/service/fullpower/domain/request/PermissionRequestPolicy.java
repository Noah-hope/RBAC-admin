package com.rbac2.unified.service.fullpower.domain.request;

import com.rbac2.unified.service.fullpower.domain.role.RoleHierarchy;
import com.rbac2.unified.service.fullpower.domain.role.RoleRepository.Permission;
import com.rbac2.unified.service.fullpower.domain.role.RoleRepository.State;
import com.rbac2.unified.service.shared.ManagementFailure;
import java.util.Comparator;
import java.util.List;
import java.util.Set;
import static com.rbac2.unified.service.shared.ManagementFailure.Reason.CONFLICT;
import static com.rbac2.unified.service.shared.ManagementFailure.Reason.FORBIDDEN;
import static com.rbac2.unified.service.shared.ManagementFailure.Reason.INVALID_REQUEST;

/** 判定权限可申请性和批准角色的最小授权要求。 */
public final class PermissionRequestPolicy {
  private PermissionRequestPolicy() {}

  /** 候选角色及会额外授予的权限。 */
  public record Candidate(State role, List<Long> extra) {}

  /** 固定管理职责不可由权限申请转授。 */
  public static boolean eligible(boolean administrator, Permission permission) {
    return !"permission-center".equals(permission.applicationCode()) || administrator
        && Set.of("user", "assignment", "audit").contains(permission.code().split(":", 2)[0]);
  }

  /** 检查申请前提，包括菜单依赖和重复待审核申请。 */
  public static void requireSubmittable(boolean administrator, Permission target, Set<Long> owned, boolean pending) {
    if (!target.available()) {
      throw new ManagementFailure(FORBIDDEN, "应用或权限已不可用。");
    }
    if (!eligible(administrator, target)) {
      throw new ManagementFailure(FORBIDDEN, "该权限属于固定管理员职责，不能通过业务角色申请。");
    }
    if (owned.contains(target.id()) || target.parentId() != null && !owned.contains(target.parentId()) || pending) {
      throw new ManagementFailure(CONFLICT, "已拥有、已有待审核申请，或尚未获得所属菜单。");
    }
  }

  /** 计算当前有效权限覆盖申请目标的候选角色。 */
  public static List<Candidate> candidates(Iterable<State> roles, RoleHierarchy graph,
                                           Permission permission, Set<Long> owned) {
    return java.util.stream.StreamSupport.stream(roles.spliterator(), false)
        .filter(role -> RoleHierarchy.BUSINESS.equals(role.type())).sorted(Comparator.comparing(State::id))
        .flatMap(role -> {
          Set<Long> rights = graph.sources(List.of(role.id()), true).keySet();
          if (!rights.contains(permission.id())) {
            return java.util.stream.Stream.empty();
          }
          List<Long> extra = rights.stream().filter(id -> id != permission.id()
              && !id.equals(permission.parentId()) && !owned.contains(id)).sorted().toList();
          return java.util.stream.Stream.of(new Candidate(role, extra));
        }).toList();
  }

  /** 批准时重新检查所选角色仍符合最小权限要求。 */
  public static void requireSelectable(long roleId, List<Candidate> candidates) {
    Candidate selected = candidates.stream().filter(candidate -> candidate.role().id() == roleId).findFirst()
        .orElseThrow(() -> new ManagementFailure(INVALID_REQUEST, "请选择包含申请权限的业务角色。"));
    if (!selected.extra().isEmpty()) {
      throw new ManagementFailure(INVALID_REQUEST, "该角色附带无关权限，请先配置最小权限角色。");
    }
  }
}
