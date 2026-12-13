package com.rbac2.unified.service.fullpower.domain.model;

import com.rbac2.unified.service.fullpower.domain.gateway.PendingPermissionRequests;
import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.Set;
import lombok.RequiredArgsConstructor;

/** 在授权事务内将已取得所需权限的待审核申请标记为已满足。 */
@RequiredArgsConstructor
public final class PermissionSettlement {
  private final PendingPermissionRequests requests;

  /** 在事务校验通过后根据最新有效权限同步申请状态。 */
  public void settle(Collection<Long> userIds) {
    if (userIds.isEmpty()) {
      return;
    }
    List<Pending> pending = requests.findPending(userIds);
    if (!pending.isEmpty()) {
      Map<Long, Set<Long>> available = requests.effectivePermissions(
          pending.stream().map(Pending::userId).distinct().toList());
      requests.satisfy(pending.stream()
          .filter(request -> available.getOrDefault(request.userId(), Set.of()).contains(request.permissionId()))
          .map(Pending::id).toList());
    }
  }

  /** 待审核申请及其所需权限。 */
  public record Pending(long id, long userId, long permissionId) {}
}
