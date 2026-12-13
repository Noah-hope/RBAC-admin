package com.rbac2.unified.service.fullpower.domain.gateway;

import com.rbac2.unified.service.fullpower.domain.model.PermissionSettlement.Pending;
import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.Set;

/** 授权写入后用于同步待审核权限申请。 */
public interface PendingPermissionRequests {

  /** 查找指定用户尚待审核的申请。 */
  List<Pending> findPending(Collection<Long> userIds);

  /** 返回已校验完整性的有效权限。 */
  Map<Long, Set<Long>> effectivePermissions(Collection<Long> userIds);

  /** 标记已由其他途径满足的申请。 */
  void satisfy(List<Long> ids);
}
