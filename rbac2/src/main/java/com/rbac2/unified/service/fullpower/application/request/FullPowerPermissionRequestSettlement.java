package com.rbac2.unified.service.fullpower.application.request;

import com.rbac2.unified.service.fullpower.domain.request.PendingPermissionRequests;
import com.rbac2.unified.service.fullpower.domain.request.PendingPermissionRequests.Pending;
import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.Set;
import lombok.RequiredArgsConstructor;
import org.springframework.context.annotation.Profile;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

/** 在授权事务内将已取得所需权限的待审核申请标记为已满足。 */
@Service
@Profile("fullpower")
@RequiredArgsConstructor
public class FullPowerPermissionRequestSettlement {
  private final PendingPermissionRequests requests;

  /** 在事务校验通过后根据最新有效权限同步申请状态。 */
  @Transactional(propagation = Propagation.MANDATORY)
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
}
