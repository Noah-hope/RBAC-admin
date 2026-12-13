package com.rbac2.unified.service.fullpower.domain.model;

import static com.rbac2.unified.service.shared.ManagementFailure.Reason.INVALID_REQUEST;

import com.rbac2.unified.service.shared.ManagementFailure;
import java.util.Comparator;
import java.util.List;
import java.util.Set;

/** 计算能够覆盖申请的角色并检查最小授权要求。 */
public final class ApprovalCandidates {
  private ApprovalCandidates() {}

  /** 候选角色及会额外授予的权限。 */
  public record Candidate(Role role, List<Long> extra) {}

  /** 计算当前有效权限覆盖申请目标的候选角色。 */
  public static List<Candidate> candidates(Iterable<Role> roles, RoleHierarchy graph,
                                           Permission permission, Set<Long> owned) {
    return java.util.stream.StreamSupport.stream(roles.spliterator(), false)
        .filter(role -> role.type() == RoleType.BUSINESS).sorted(Comparator.comparing(Role::id))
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
